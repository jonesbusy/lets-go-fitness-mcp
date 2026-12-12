package io.github.jonesbusy.letsgo.mcp;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/** Structured tool results. Their shape is the tools' output schema. */
public final class Results {

    private Results() {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Club(
            @JsonPropertyDescription("Club name, e.g. 'Préverenges'")
            String name,

            @JsonPropertyDescription("URL slug, usable as the 'club' argument of list_courses")
            String slug,

            String city,
            @JsonPropertyDescription("Canton code, e.g. VD") String canton,
            String address,
            @JsonPropertyDescription("Public club page") String url) {}

    public record Clubs(int count, List<Club> clubs) {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Course(
            @JsonPropertyDescription("Course name, e.g. ZUMBA")
            String title,

            @JsonPropertyDescription("Local date, yyyy-MM-dd")
            String date,

            @JsonPropertyDescription("Local day of week, e.g. MONDAY")
            String dayOfWeek,

            @JsonPropertyDescription("Local start time, HH:mm")
            String start,

            @JsonPropertyDescription("Local end time, HH:mm")
            String end,

            @JsonPropertyDescription("Whether the class can be booked")
            boolean bookable) {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Courses(
            Club club,

            @JsonPropertyDescription("Requested day, yyyy-MM-dd; absent when all published days are returned")
            String date,

            int count,
            List<Course> courses,

            @JsonPropertyDescription("Why the list may be empty or partial")
            String note) {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record ClubMatch(
            Club club,

            @JsonPropertyDescription("Distance from the requested club in km, 0 for the club itself")
            double distanceKm,

            List<Course> courses) {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record CourseSearch(
            @JsonPropertyDescription("Requested course type")
            String course,

            @JsonPropertyDescription("Requested day, yyyy-MM-dd; absent when all published days are searched")
            String date,

            @JsonPropertyDescription("Slugs of the clubs searched: the requested club then its nearby clubs")
            List<String> searched,

            int count,

            @JsonPropertyDescription("Clubs having the course, nearest first")
            List<ClubMatch> matches,

            @JsonPropertyDescription("Clubs that could not be read, or why the result is derived or empty")
            String note) {}
}
