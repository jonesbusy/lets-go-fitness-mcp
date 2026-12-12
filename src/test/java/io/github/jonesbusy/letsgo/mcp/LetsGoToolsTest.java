package io.github.jonesbusy.letsgo.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkiverse.mcp.server.ToolCallException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Fixtures were captured on Saturday 2026-12-12: they publish Monday 2026-12-07 to Saturday 2026-12-19
 * (the current week plus one week ahead).
 */
class LetsGoToolsTest {

    private static LocalSite site;
    private LetsGoTools tools;
    private LetsGoClient client;

    @BeforeAll
    static void startSite() throws Exception {
        site = new LocalSite();
    }

    @AfterAll
    static void stopSite() {
        site.close();
    }

    @BeforeEach
    void wire() {
        site.reset();
        at("2026-12-12T10:00:00Z");
    }

    private void at(String instant) {
        client = new LetsGoClient();
        client.mapper = new ObjectMapper();
        client.baseUrl = site.url();
        client.ttl = Duration.ZERO;
        tools = new LetsGoTools();
        tools.client = client;
        tools.clock = Clock.fixed(Instant.parse(instant), LetsGoTools.ZONE);
    }

    // ---- clubs

    @Test
    void listsAllClubsOfTheDirectory() {
        Results.Clubs all = tools.listClubs(null);
        assertThat(all.count()).isEqualTo(66);
        assertThat(all.clubs()).extracting(Results.Club::slug).contains("preverenges", "nyon", "lausanne-flon");
    }

    @Test
    void clubDetailsAreMapped() {
        Results.Club club = tools.listClubs("preverenges").clubs().get(0);
        assertThat(club.name()).isEqualTo("Préverenges");
        assertThat(club.canton()).isEqualTo("VD");
        assertThat(club.address()).isEqualTo("Ch. du Vuasset 2, 1028 Préverenges");
        assertThat(club.url()).isEqualTo(site.url() + "/fr/club/preverenges/");
    }

    @Test
    void clubFilterIsAccentAndCaseInsensitive() {
        assertThat(tools.listClubs("PRÉVERENGES").clubs())
                .extracting(Results.Club::slug)
                .containsExactly("preverenges");
        assertThat(tools.listClubs("lausanne").clubs())
                .extracting(Results.Club::slug)
                .contains("lausanne-flon", "lausanne-grancy");
        assertThat(tools.listClubs("nowhere").clubs()).isEmpty();
    }

    // ---- club resolution

    @ParameterizedTest
    @ValueSource(strings = {"Préverenges", "preverenges", "PREVERENGES", "  Preverenges "})
    void resolvesClubByNameOrSlug(String query) {
        assertThat(tools.listCourses(query, "2026-12-15").club().slug()).isEqualTo("preverenges");
    }

    @Test
    void resolvesClubByCity() {
        assertThat(tools.listCourses("Nyon", "2026-12-15").club().slug()).isEqualTo("nyon");
    }

    @Test
    void ambiguousClubListsTheCandidates() {
        assertThatThrownBy(() -> tools.listCourses("lausanne", "2026-12-15"))
                .isInstanceOf(ToolCallException.class)
                .hasMessageContaining("ambiguous")
                .hasMessageContaining("lausanne-flon")
                .hasMessageContaining("lausanne-grancy");
    }

    @Test
    void unknownOrBlankClubIsRejected() {
        assertThatThrownBy(() -> tools.listCourses("atlantis", null))
                .isInstanceOf(ToolCallException.class)
                .hasMessageContaining("list_clubs");
        assertThatThrownBy(() -> tools.listCourses(" ", null)).isInstanceOf(ToolCallException.class);
        assertThatThrownBy(() -> tools.listCourses(null, null)).isInstanceOf(ToolCallException.class);
    }

    @Test
    void clubInDirectoryButWithoutPageIsAnError() {
        // 'bern-city' is in the directory but this site has no fixture for it: 404.
        assertThatThrownBy(() -> tools.listCourses("bern-city", "2026-12-15"))
                .isInstanceOf(ToolCallException.class)
                .hasMessageContaining("not found");
    }

    // ---- courses of a day, three clubs

    @Test
    void preverengesTuesdayMatchesTheSite() {
        Results.Courses r = tools.listCourses("preverenges", "2026-12-15");
        assertThat(r.date()).isEqualTo("2026-12-15");
        assertThat(r.note()).isNull();
        assertThat(r.count()).isEqualTo(4).isEqualTo(r.courses().size());
        assertThat(r.courses()).extracting(Results.Course::dayOfWeek).containsOnly("TUESDAY");
        assertThat(r.courses()).extracting(Results.Course::start).isSorted();
        assertThat(r.courses())
                .extracting(Results.Course::title, Results.Course::start, Results.Course::end)
                .contains(
                        org.assertj.core.groups.Tuple.tuple("CROSS TRAINING", "12:15", "13:00"),
                        org.assertj.core.groups.Tuple.tuple("ZUMBA", "18:00", "19:00"));
    }

    @Test
    void nyonAndLausanneHaveTheirOwnSchedule() {
        Results.Courses nyon = tools.listCourses("nyon", "2026-12-16");
        Results.Courses flon = tools.listCourses("lausanne-flon", "2026-12-16");
        assertThat(nyon.count()).isEqualTo(5);
        assertThat(flon.count()).isEqualTo(11);
        assertThat(flon.courses()).extracting(Results.Course::start).isSorted();
        assertThat(nyon.club().name()).isNotEqualTo(flon.club().name());
    }

    @ParameterizedTest
    @ValueSource(strings = {"preverenges", "nyon", "lausanne-flon"})
    void everyDayOfTheWindowIsAnswerable(String club) {
        for (int d = 7; d <= 19; d++) {
            String day = "2026-12-" + String.format("%02d", d);
            Results.Courses r = tools.listCourses(club, day);
            assertThat(r.courses()).as(club + " " + day).isNotEmpty();
            assertThat(r.courses()).allSatisfy(c -> assertThat(c.date()).isEqualTo(day));
        }
    }

    @Test
    void withoutDayAllPublishedClassesAreReturnedInOrder() {
        Results.Courses r = tools.listCourses("preverenges", null);
        assertThat(r.date()).isNull();
        assertThat(r.count()).isEqualTo(41);
        assertThat(r.courses()).extracting(c -> c.date() + " " + c.start()).isSorted();
    }

    // ---- days

    @Test
    void todayAndTomorrowFollowTheClockInZurichTime() {
        at("2026-12-14T23:30:00Z"); // 00:30 on Tuesday 15 in Zurich
        assertThat(tools.listCourses("nyon", "today").date()).isEqualTo("2026-12-15");
        assertThat(tools.listCourses("nyon", "tomorrow").date()).isEqualTo("2026-12-16");
        assertThat(tools.listCourses("nyon", "demain").date()).isEqualTo("2026-12-16");
    }

    @Test
    void weekdayNameMeansThatWeekdayOfTheCurrentWeekEvenIfPassed() {
        // Saturday 12th: Wednesday of the current week is the 9th, already passed.
        Results.Courses r = tools.listCourses("preverenges", "wednesday");
        assertThat(r.date()).isEqualTo("2026-12-09");
        assertThat(r.courses()).isNotEmpty().extracting(Results.Course::date).containsOnly("2026-12-09");
        assertThat(tools.listCourses("preverenges", "Mercredi").date()).isEqualTo("2026-12-09");
        assertThat(tools.listCourses("preverenges", "MITTWOCH").date()).isEqualTo("2026-12-09");
        assertThat(tools.listCourses("preverenges", "sunday").date()).isEqualTo("2026-12-13");
    }

    @Test
    void weekdayNameOnAMondayIsThatSameDay() {
        at("2026-12-14T08:00:00Z");
        assertThat(tools.listCourses("preverenges", "monday").date()).isEqualTo("2026-12-14");
    }

    @Test
    void datesBeyondOneWeekAheadAreRefused() {
        assertThat(tools.listCourses("nyon", "2026-12-19").courses()).isNotEmpty(); // exactly +7
        assertThatThrownBy(() -> tools.listCourses("nyon", "2026-12-20"))
                .isInstanceOf(ToolCallException.class)
                .hasMessageContaining("one week ahead");
        assertThatThrownBy(() -> tools.listCourses("nyon", "2027-03-01")).isInstanceOf(ToolCallException.class);
    }

    @Test
    void datesBeforeTheCurrentWeekAreRefused() {
        assertThat(tools.listCourses("nyon", "2026-12-07").courses()).isNotEmpty(); // Monday of the week
        assertThatThrownBy(() -> tools.listCourses("nyon", "2026-12-06")).isInstanceOf(ToolCallException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"soon", "2026-13-01", "15/12/2026", "next week", "2026-12-1"})
    void invalidDaysAreRefused(String day) {
        assertThatThrownBy(() -> tools.listCourses("nyon", day))
                .isInstanceOf(ToolCallException.class)
                .hasMessageContaining("Invalid day");
    }

    @Test
    void blankDayMeansAllPublishedDays() {
        assertThat(tools.listCourses("nyon", "  ").date()).isNull();
    }

    @Test
    void notYetPublishedDayIsDerivedFromTheRecurringWeek() {
        // Wednesday 16th is published on the 12th. Move to Sunday 13th, 18:00: +7 is Sunday 20th,
        // which the fixtures do not publish (they end on Saturday 19th).
        at("2026-12-13T17:00:00Z");
        Results.Courses r = tools.listCourses("preverenges", "2026-12-20");
        assertThat(r.note()).contains("recurring");
        assertThat(r.courses()).isNotEmpty().allSatisfy(c -> {
            assertThat(c.date()).isEqualTo("2026-12-20");
            assertThat(c.dayOfWeek()).isEqualTo("SUNDAY");
        });
        // Same classes as the published Sunday of the current week, only shifted.
        Results.Courses published = tools.listCourses("preverenges", "2026-12-13");
        assertThat(r.courses())
                .extracting(Results.Course::title, Results.Course::start, Results.Course::end)
                .containsExactlyElementsOf(published.courses().stream()
                        .map(c -> org.assertj.core.groups.Tuple.tuple(c.title(), c.start(), c.end()))
                        .toList());
    }

    // ---- upstream failures and odd data

    @Test
    void upstreamServerErrorIsRetriedOnce() {
        site.override("nyon", 503, "oops");
        assertThatThrownBy(() -> tools.listCourses("nyon", "2026-12-15"))
                .isInstanceOf(ToolCallException.class)
                .hasMessageContaining("HTTP 503");
        assertThat(site.hits("nyon")).isEqualTo(2);
    }

    @Test
    void clientErrorIsNotRetried() {
        site.override("nyon", 403, "no");
        assertThatThrownBy(() -> tools.listCourses("nyon", "2026-12-15"))
                .isInstanceOf(ToolCallException.class)
                .hasMessageContaining("HTTP 403");
        assertThat(site.hits("nyon")).isEqualTo(1);
    }

    @Test
    void malformedJsonBecomesAToolError() {
        site.override("nyon", 200, "{not json");
        assertThatThrownBy(() -> tools.listCourses("nyon", "2026-12-15")).isInstanceOf(ToolCallException.class);
    }

    @Test
    void unexpectedShapeBecomesAToolError() {
        site.override("nyon", 200, "{\"result\":{}}");
        assertThatThrownBy(() -> tools.listCourses("nyon", "2026-12-15"))
                .isInstanceOf(ToolCallException.class)
                .hasMessageContaining("Unexpected");
    }

    @Test
    void malformedAndDuplicateEventsAreSkipped() {
        site.override(
                "nyon",
                200,
                """
                {"result":{"serverData":{"planning":{"events":[
                  {"start":"2026-12-15 09:00:00","end":"2026-12-15 10:00:00","title":"YOGA","bookable":1},
                  {"start":"2026-12-15 09:00:00","end":"2026-12-15 10:00:00","title":"YOGA","bookable":1},
                  {"start":"garbage","end":"2026-12-15 10:00:00","title":"BAD","bookable":1},
                  {"start":"2026-12-15 11:00:00","end":"2026-12-15 12:00:00","title":" ","bookable":1},
                  {"start":"2026-12-15 08:00:00","end":"2026-12-15 08:45:00","name":"SPIN","bookable":0}
                ]}}}}
                """);
        Results.Courses r = tools.listCourses("nyon", "2026-12-15");
        assertThat(r.courses()).extracting(Results.Course::title).containsExactly("SPIN", "YOGA");
        assertThat(r.courses().get(0).bookable()).isFalse();
    }

    @Test
    void clubWithoutClassesSaysSo() {
        site.override("nyon", 200, "{\"result\":{\"serverData\":{\"planning\":{\"events\":[]}}}}");
        Results.Courses r = tools.listCourses("nyon", "2026-12-15");
        assertThat(r.courses()).isEmpty();
        assertThat(r.note()).contains("no classes");
    }

    @Test
    void emptyPublishedDayExplainsItself() {
        site.override(
                "nyon",
                200,
                "{\"result\":{\"serverData\":{\"planning\":{\"events\":["
                        + "{\"start\":\"2026-12-14 09:00:00\",\"end\":\"2026-12-14 10:00:00\",\"title\":\"YOGA\"},"
                        + "{\"start\":\"2026-12-17 09:00:00\",\"end\":\"2026-12-17 10:00:00\",\"title\":\"YOGA\"}]}}}}");
        Results.Courses r = tools.listCourses("nyon", "2026-12-15");
        assertThat(r.courses()).isEmpty();
        assertThat(r.note()).contains("No class");
    }

    // ---- find_course: Préverenges' nearby clubs are Morges (1.804 km), Ecublens and Crissier (no fixture: 404)

    @Test
    void findsTheCourseInTheClubAndItsNearbyClubsNearestFirst() {
        // Pilates: Préverenges on Mondays and Thursdays, Morges on Wednesdays.
        Results.CourseSearch r = tools.findCourse("Préverenges", CourseType.PILATES, "2026-12-16");
        assertThat(r.date()).isEqualTo("2026-12-16");
        assertThat(r.searched()).containsExactly("preverenges", "morges", "ecublens", "crissier");
        assertThat(r.matches()).extracting(m -> m.club().slug()).containsExactly("morges");
        assertThat(r.matches().get(0).courses())
                .extracting(Results.Course::start)
                .containsExactly("09:15");
        assertThat(tools.findCourse("preverenges", CourseType.PILATES, null).matches())
                .extracting(m -> m.club().slug())
                .containsExactly("preverenges", "morges");
        assertThat(r.matches()).extracting(Results.ClubMatch::distanceKm).isSorted();
        assertThat(r.matches())
                .allSatisfy(m -> assertThat(m.courses()).isNotEmpty().allSatisfy(c -> {
                    assertThat(c.title()).containsIgnoringCase("pilates");
                    assertThat(c.date()).isEqualTo("2026-12-16");
                }));
        assertThat(r.note()).contains("Could not read").contains("ecublens").contains("crissier");
    }

    @Test
    void nearbyClubIsReportedWithItsDistanceAndDirectoryDetails() {
        Results.CourseSearch r = tools.findCourse("preverenges", CourseType.CONDITIONING, null);
        assertThat(r.matches()).singleElement().satisfies(m -> {
            assertThat(m.club().slug()).isEqualTo("morges");
            assertThat(m.club().name()).isEqualTo("Morges");
            assertThat(m.distanceKm()).isEqualTo(1.804);
        });
    }

    @Test
    void courseMatchIgnoresTheClubSpelling() {
        // Préverenges spells 'CROSS COMBAT', Morges 'Cross COMBAT'.
        Results.CourseSearch r = tools.findCourse("preverenges", CourseType.CROSS_COMBAT, null);
        assertThat(r.matches()).extracting(m -> m.club().slug()).containsExactly("preverenges", "morges");
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
        "BODY PUMP HEAVY, BODYPUMP",
        "Chrismas Bodypump, BODYPUMP",
        "BODYPOSTURAL, BODY_POSTURAL",
        "KICK BOXING, KICKBOXING",
        "Go Rox, GOROX",
        "HYROX Training, HYROX",
        "HIIT BOXING, HIIT_BOXING",
        "HIIT, HIIT",
        "BODYSTEP, BODYSTEP",
        "STEP RENFO, STEP",
        "GO FURY™, GO_FURY",
        "SH'BAM, SHBAM",
        "MOBILITÉ, MOBILITY",
        "Power Yoga, YOGA",
        "RPM VIRTUAL, RPM",
        "PUMP, PUMP"
    })
    void scheduleTitlesMapToACourseType(String title, CourseType expected) {
        assertThat(CourseType.of(title)).contains(expected);
    }

    @Test
    void unknownTitlesHaveNoCourseType() {
        assertThat(CourseType.of("APÉRO DE NOËL")).isEmpty();
        assertThat(CourseType.of("Bootcamp")).isEmpty();
    }

    @Test
    void noMatchExplainsItself() {
        Results.CourseSearch r = tools.findCourse("preverenges", CourseType.AQUAGYM, "tomorrow");
        assertThat(r.count()).isZero();
        assertThat(r.note()).contains("No AQUAGYM class found on 2026-12-13");
    }

    @Test
    void courseIsRequired() {
        assertThatThrownBy(() -> tools.findCourse("preverenges", null, null))
                .isInstanceOf(ToolCallException.class)
                .hasMessageContaining("'course' is required");
    }

    // ---- caching

    @Test
    void scheduleIsCachedWithinTheTtl() {
        client.ttl = Duration.ofMinutes(5);
        tools.listCourses("nyon", "2026-12-15");
        tools.listCourses("nyon", "2026-12-16");
        assertThat(site.hits("nyon")).isEqualTo(1);
        tools.listCourses("preverenges", "2026-12-15");
        assertThat(site.hits("preverenges")).isEqualTo(1); // the directory fetch already cached this page
    }

    @Test
    void directoryIsFetchedOnce() {
        tools.listClubs(null);
        tools.listClubs("nyon");
        tools.listClubs("lausanne");
        assertThat(site.hits("preverenges")).isEqualTo(1);
    }

    @Test
    void directoryFallsBackToAnotherClubPage() {
        site.override("preverenges", 500, "down");
        assertThat(tools.listClubs(null).count()).isEqualTo(66);
        assertThat(List.of(site.hits("nyon"))).containsExactly(1);
    }
}
