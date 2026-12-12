package io.github.jonesbusy.letsgo.mcp;

import io.github.jonesbusy.letsgo.mcp.LetsGoClient.ClubInfo;
import io.github.jonesbusy.letsgo.mcp.LetsGoClient.ClubPage;
import io.github.jonesbusy.letsgo.mcp.LetsGoClient.Event;
import io.quarkiverse.mcp.server.Tool;
import io.quarkiverse.mcp.server.Tool.Annotations;
import io.quarkiverse.mcp.server.ToolArg;
import io.quarkiverse.mcp.server.ToolCallException;
import jakarta.inject.Inject;
import java.text.Normalizer;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/** Read-only MCP tools over the public Lets Go Fitness schedule. */
public class LetsGoTools {

    static final ZoneId ZONE = ZoneId.of("Europe/Zurich");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm");

    @Inject
    LetsGoClient client;

    private static final Map<String, DayOfWeek> WEEKDAYS = Map.ofEntries(
            Map.entry("monday", DayOfWeek.MONDAY),
            Map.entry("lundi", DayOfWeek.MONDAY),
            Map.entry("montag", DayOfWeek.MONDAY),
            Map.entry("tuesday", DayOfWeek.TUESDAY),
            Map.entry("mardi", DayOfWeek.TUESDAY),
            Map.entry("dienstag", DayOfWeek.TUESDAY),
            Map.entry("wednesday", DayOfWeek.WEDNESDAY),
            Map.entry("mercredi", DayOfWeek.WEDNESDAY),
            Map.entry("mittwoch", DayOfWeek.WEDNESDAY),
            Map.entry("thursday", DayOfWeek.THURSDAY),
            Map.entry("jeudi", DayOfWeek.THURSDAY),
            Map.entry("donnerstag", DayOfWeek.THURSDAY),
            Map.entry("friday", DayOfWeek.FRIDAY),
            Map.entry("vendredi", DayOfWeek.FRIDAY),
            Map.entry("freitag", DayOfWeek.FRIDAY),
            Map.entry("saturday", DayOfWeek.SATURDAY),
            Map.entry("samedi", DayOfWeek.SATURDAY),
            Map.entry("samstag", DayOfWeek.SATURDAY),
            Map.entry("sunday", DayOfWeek.SUNDAY),
            Map.entry("dimanche", DayOfWeek.SUNDAY),
            Map.entry("sonntag", DayOfWeek.SUNDAY));

    Clock clock = Clock.system(ZONE);

    @Tool(
            name = "list_clubs",
            description = "List Lets Go Fitness clubs in Switzerland, optionally filtered by a name, city or slug"
                    + " substring (accent-insensitive). Use it to find the club slug.",
            annotations = @Annotations(readOnlyHint = true, openWorldHint = true),
            structuredContent = true)
    public Results.Clubs listClubs(
            @ToolArg(description = "Filter, e.g. 'lausanne' or 'preverenges'. Omit for all clubs.", required = false)
                    String query) {
        return call(() -> {
            List<Results.Club> clubs = client.clubs().stream()
                    .filter(c -> query == null || query.isBlank() || matches(c, query))
                    .map(this::toClub)
                    .toList();
            return new Results.Clubs(clubs.size(), clubs);
        });
    }

    @Tool(
            name = "list_courses",
            description = "List the group classes of a Lets Go Fitness club, optionally for one day."
                    + " Classes recur weekly; only the current week and one week ahead can be answered.",
            annotations = @Annotations(readOnlyHint = true, openWorldHint = true),
            structuredContent = true)
    public Results.Courses listCourses(
            @ToolArg(description = "Club name, city or slug, e.g. 'Préverenges' or 'lausanne-flon'.") String club,
            @ToolArg(
                            description = "Day: yyyy-MM-dd, 'today', 'tomorrow' or a weekday name (that weekday of the"
                                    + " current Mon-Sun week, even if passed). Max one week ahead (Europe/Zurich)."
                                    + " Omit for every published day.",
                            required = false)
                    String day) {
        return call(() -> {
            ClubInfo info = resolve(club);
            LocalDate date = parseDay(day);
            List<Event> events = client.fetch(info.slug()).events();
            Selection s = select(events, date);
            List<Results.Course> courses = toCourses(s.events());
            String note = s.note();
            if (courses.isEmpty() && note == null) {
                note = events.isEmpty() ? "The club published no classes." : "No class on that day.";
            }
            return new Results.Courses(
                    toClub(info), date == null ? null : date.toString(), courses.size(), courses, note);
        });
    }

    @Tool(
            name = "find_course",
            description = "Find where a group class takes place: searches a Lets Go Fitness club and its nearby"
                    + " clubs (as listed by the site, with distance in km), optionally on one day."
                    + " Returns the clubs having the class, nearest first.",
            annotations = @Annotations(readOnlyHint = true, openWorldHint = true),
            structuredContent = true)
    public Results.CourseSearch findCourse(
            @ToolArg(description = "Starting club name, city or slug, e.g. 'Préverenges'.") String club,
            @ToolArg(
                            description =
                                    "Course type, e.g. ZUMBA. Club titles are matched to it whatever their spelling"
                                            + " ('BODY PUMP HEAVY' is BODYPUMP, 'Power Yoga' is YOGA).")
                    CourseType course,
            @ToolArg(
                            description = "Day: yyyy-MM-dd, 'today', 'tomorrow' or a weekday name (that weekday of the"
                                    + " current Mon-Sun week). Max one week ahead. Omit for every published day.",
                            required = false)
                    String day) {
        return call(() -> {
            if (course == null) {
                throw new ToolCallException("'course' is required, e.g. ZUMBA.");
            }
            ClubInfo origin = resolve(club);
            LocalDate date = parseDay(day);
            ClubPage originPage = client.fetch(origin.slug());
            Map<String, ClubInfo> bySlug = new HashMap<>();
            client.clubs().forEach(c -> bySlug.put(c.slug(), c));
            List<String> searched = new ArrayList<>();
            List<String> failed = new ArrayList<>();
            List<String> derived = new ArrayList<>();
            List<Results.ClubMatch> matches = new ArrayList<>();
            List<LetsGoClient.Nearby> targets = new ArrayList<>();
            targets.add(new LetsGoClient.Nearby(origin.slug(), 0));
            targets.addAll(originPage.nearby());
            for (LetsGoClient.Nearby target : targets) {
                if (searched.contains(target.slug())) {
                    continue;
                }
                searched.add(target.slug());
                List<Event> events;
                try {
                    events = target.slug().equals(origin.slug())
                            ? originPage.events()
                            : client.fetch(target.slug()).events();
                } catch (RuntimeException e) {
                    failed.add(target.slug());
                    continue;
                }
                Selection s = select(events, date);
                List<Results.Course> courses = toCourses(s.events().stream()
                        .filter(e -> CourseType.of(e.title()).orElse(null) == course)
                        .toList());
                if (!courses.isEmpty()) {
                    if (s.note() != null) {
                        derived.add(target.slug());
                    }
                    ClubInfo info =
                            bySlug.getOrDefault(target.slug(), new ClubInfo(target.slug(), target.slug(), "", "", ""));
                    matches.add(new Results.ClubMatch(toClub(info), target.distanceKm(), courses));
                }
            }
            matches.sort(Comparator.comparingDouble(Results.ClubMatch::distanceKm));
            List<String> notes = new ArrayList<>();
            if (!failed.isEmpty()) {
                notes.add("Could not read: " + String.join(", ", failed) + ".");
            }
            if (!derived.isEmpty()) {
                notes.add("Not published yet for " + String.join(", ", derived)
                        + ": derived from the recurring weekly schedule.");
            }
            if (matches.isEmpty()) {
                notes.add("No " + course + " class found" + (date == null ? "" : " on " + date)
                        + " in these clubs. Try another day or club.");
            }
            return new Results.CourseSearch(
                    course.name(),
                    date == null ? null : date.toString(),
                    searched,
                    matches.size(),
                    matches,
                    notes.isEmpty() ? null : String.join(" ", notes));
        });
    }

    private record Selection(List<Event> events, String note) {}

    /** Events of a day (or all when {@code date} is null), deriving unpublished days from the current week. */
    private Selection select(List<Event> events, LocalDate date) {
        if (date == null) {
            return new Selection(events, null);
        }
        String note = null;
        List<Event> selected;
        if (events.isEmpty()) {
            selected = List.of();
        } else if (date.isAfter(lastPublished(events))) {
            // Not published yet: classes recur weekly, so reuse the same weekday of the current week.
            LocalDate monday = weekStart(LocalDate.now(clock));
            selected = events.stream()
                    .filter(e -> !e.start().toLocalDate().isBefore(monday)
                            && !e.start().toLocalDate().isAfter(monday.plusDays(6))
                            && e.start().getDayOfWeek() == date.getDayOfWeek())
                    .map(e -> new Event(
                            e.title(),
                            date.atTime(e.start().toLocalTime()),
                            date.atTime(e.end().toLocalTime()),
                            e.bookable()))
                    .toList();
            note = "Not published yet: derived from the recurring weekly schedule (same weekday this week).";
        } else {
            selected = events.stream()
                    .filter(e -> e.start().toLocalDate().equals(date))
                    .toList();
        }
        return new Selection(selected, note);
    }

    private static List<Results.Course> toCourses(List<Event> events) {
        return events.stream()
                .sorted(Comparator.comparing(Event::start))
                .map(LetsGoTools::toCourse)
                .toList();
    }

    private static LocalDate lastPublished(List<Event> events) {
        return events.stream()
                .map(e -> e.start().toLocalDate())
                .max(Comparator.naturalOrder())
                .orElseThrow();
    }

    private static LocalDate weekStart(LocalDate d) {
        return d.minusDays(d.getDayOfWeek().getValue() - 1L);
    }

    ClubInfo resolve(String query) {
        if (query == null || query.isBlank()) {
            throw new ToolCallException("'club' is required. Use list_clubs to find one.");
        }
        String q = normalize(query);
        List<ClubInfo> all = client.clubs();
        List<ClubInfo> exact = all.stream()
                .filter(c -> normalize(c.slug()).equals(q)
                        || normalize(c.name()).equals(q)
                        || normalize(c.city()).equals(q))
                .toList();
        List<ClubInfo> found =
                exact.isEmpty() ? all.stream().filter(c -> matches(c, query)).toList() : exact;
        if (found.size() == 1) {
            return found.get(0);
        }
        if (found.isEmpty()) {
            throw new ToolCallException("No club matches '" + query + "'. Use list_clubs to browse the clubs.");
        }
        throw new ToolCallException("'" + query + "' is ambiguous, pick one slug: "
                + found.stream().map(ClubInfo::slug).toList());
    }

    /**
     * Resolves a day. Weekday names mean that weekday of the current Monday-Sunday week, even when it already
     * passed. Dates are accepted from the Monday of the current week up to one week ahead.
     */
    LocalDate parseDay(String day) {
        if (day == null || day.isBlank()) {
            return null;
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate monday = weekStart(today);
        String key = day.trim().toLowerCase(Locale.ROOT);
        DayOfWeek weekday = WEEKDAYS.get(key);
        if (weekday != null) {
            return monday.plusDays(weekday.getValue() - 1L);
        }
        LocalDate date;
        switch (key) {
            case "today", "aujourd'hui", "heute" -> date = today;
            case "tomorrow", "demain", "morgen" -> date = today.plusDays(1);
            default -> {
                try {
                    date = LocalDate.parse(key);
                } catch (DateTimeParseException e) {
                    throw new ToolCallException("Invalid day '" + day
                            + "'. Use yyyy-MM-dd, 'today', 'tomorrow' or a weekday name such as 'wednesday'.");
                }
            }
        }
        LocalDate max = today.plusDays(7);
        if (date.isBefore(monday) || date.isAfter(max)) {
            throw new ToolCallException("Only " + monday + " to " + max
                    + " can be answered (current week up to one week ahead), got " + date + ".");
        }
        return date;
    }

    private static boolean matches(ClubInfo c, String query) {
        String q = normalize(query);
        return normalize(c.name()).contains(q)
                || normalize(c.city()).contains(q)
                || normalize(c.slug()).contains(q);
    }

    static String normalize(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replace('-', ' ')
                .trim();
    }

    private Results.Club toClub(ClubInfo c) {
        return new Results.Club(c.name(), c.slug(), c.city(), c.canton(), c.address(), client.clubUrl(c.slug()));
    }

    private static Results.Course toCourse(Event e) {
        return new Results.Course(
                e.title(),
                e.start().toLocalDate().toString(),
                e.start().getDayOfWeek().toString(),
                e.start().format(HOUR),
                e.end().format(HOUR),
                e.bookable());
    }

    private static <T> T call(Supplier<T> body) {
        try {
            return body.get();
        } catch (ToolCallException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ToolCallException(e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }
}
