package io.github.jonesbusy.letsgo.mcp;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Reads the public Gatsby {@code page-data.json} of a club page on letsgofitness.ch. It carries the club directory
 * ({@code allStrapiClub}) and the live Virtuagym schedule ({@code serverData.planning.events}), typically the current
 * and the next week.
 */
@ApplicationScoped
public class LetsGoClient {

    static final String LOCALE = "fr";
    /** Any club page returns the full club directory. */
    static final String DIRECTORY_SLUG = "preverenges";

    record ClubInfo(String name, String slug, String city, String canton, String address) {}

    record Event(String title, LocalDateTime start, LocalDateTime end, boolean bookable) {}

    /** A club the site lists as near this one, with its distance in km. */
    record Nearby(String slug, double distanceKm) {}

    record ClubPage(List<ClubInfo> directory, List<Event> events, List<Nearby> nearby) {}

    static final int MAX_BODY_BYTES = 8 * 1024 * 1024;
    private static final List<String> DIRECTORY_SLUGS = List.of(DIRECTORY_SLUG, "nyon");

    @Inject
    ObjectMapper mapper;

    @ConfigProperty(name = "letsgo.base-url", defaultValue = "https://www.letsgofitness.ch")
    String baseUrl;

    /** How long a club schedule is reused. Zero disables the cache. */
    Duration ttl = Duration.ofMinutes(5);

    private final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private volatile List<ClubInfo> directoryCache;

    private record Cached(ClubPage page, long nanos) {}

    public String clubUrl(String slug) {
        return baseUrl + "/" + LOCALE + "/club/" + slug + "/";
    }

    public List<ClubInfo> clubs() {
        List<ClubInfo> cached = directoryCache;
        if (cached != null) {
            return cached;
        }
        RuntimeException last = null;
        for (String slug : DIRECTORY_SLUGS) {
            try {
                List<ClubInfo> directory = fetch(slug).directory();
                if (!directory.isEmpty()) {
                    return directoryCache = directory;
                }
                last = new IllegalStateException("The club directory is empty");
            } catch (RuntimeException e) {
                last = e;
            }
        }
        throw last;
    }

    public ClubPage fetch(String slug) {
        Cached hit = cache.get(slug);
        if (hit != null && System.nanoTime() - hit.nanos() < ttl.toNanos()) {
            return hit.page();
        }
        ClubPage page = download(slug);
        cache.put(slug, new Cached(page, System.nanoTime()));
        return page;
    }

    private ClubPage download(String slug) {
        URI uri = URI.create(baseUrl + "/page-data/" + LOCALE + "/club/" + slug + "/page-data.json");
        IllegalStateException failure = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                HttpResponse<InputStream> response = http.send(
                        HttpRequest.newBuilder(uri)
                                .timeout(Duration.ofSeconds(20))
                                .header("Accept", "application/json")
                                .header("User-Agent", "lets-go-fitness-mcp")
                                .build(),
                        HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream in = response.body()) {
                    int status = response.statusCode();
                    if (status == 404) {
                        throw new IllegalArgumentException("Club page not found: " + slug);
                    }
                    if (status != 200) {
                        failure = new IllegalStateException("letsgofitness.ch answered HTTP " + status);
                        if (status >= 500) {
                            continue;
                        }
                        throw failure;
                    }
                    byte[] body = in.readNBytes(MAX_BODY_BYTES + 1);
                    if (body.length > MAX_BODY_BYTES) {
                        throw new IllegalStateException("letsgofitness.ch answered an unexpectedly large body");
                    }
                    return parse(mapper.readTree(body));
                }
            } catch (IOException e) {
                failure = new IllegalStateException("Cannot read the Lets Go Fitness schedule: " + e.getMessage(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while reading the schedule", e);
            }
        }
        throw failure;
    }

    ClubPage parse(JsonNode root) {
        JsonNode result = root.path("result");
        List<ClubInfo> directory = new ArrayList<>();
        for (JsonNode c : result.path("data").path("allStrapiClub").path("nodes")) {
            JsonNode a = c.path("address");
            String address = (a.path("addressLine1").asString("") + ", "
                            + a.path("postalCode").asString("") + " "
                            + a.path("city").asString(""))
                    .trim();
            directory.add(new ClubInfo(
                    c.path("name").asString(),
                    c.path("deeplink").asString().replace("/", ""),
                    a.path("city").asString(""),
                    a.path("stateProvince").asString(""),
                    address));
        }
        if (!result.path("data").has("allStrapiClub")
                && !result.path("serverData").has("planning")) {
            throw new IllegalStateException("Unexpected page-data format from letsgofitness.ch");
        }
        List<Event> events = new ArrayList<>();
        for (JsonNode e : result.path("serverData").path("planning").path("events")) {
            try {
                Event event = new Event(
                        e.path("title").asString(e.path("name").asString("")).trim(),
                        parseTime(e.path("start").asString()),
                        parseTime(e.path("end").asString()),
                        e.path("bookable").asInt(0) == 1);
                if (!event.title().isEmpty() && !events.contains(event)) {
                    events.add(event);
                }
            } catch (DateTimeParseException ignored) {
                // Skip a malformed event rather than failing the whole schedule.
            }
        }
        List<Nearby> nearby = new ArrayList<>();
        for (JsonNode n : result.path("serverData").path("nearbyClubs")) {
            String slug = n.path("deeplink").asString("").replace("/", "");
            if (!slug.isEmpty() && n.path("clubDistance").isNumber()) {
                nearby.add(new Nearby(slug, n.path("clubDistance").asDouble()));
            }
        }
        return new ClubPage(directory, events, nearby);
    }

    private static LocalDateTime parseTime(String s) {
        return LocalDateTime.parse(s.replace(' ', 'T'));
    }
}
