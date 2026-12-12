package io.github.jonesbusy.letsgo.mcp;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.List;

/** Structured tool results. Their shape is the tools' output schema. */
public final class Results {

    private Results() {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Club(
            @JsonPropertyDescription("Club name, e.g. 'Préverenges'") String name,
            @JsonPropertyDescription("URL slug, usable as the 'club' argument of list_courses") String slug,
            String city,
            @JsonPropertyDescription("Canton code, e.g. VD") String canton,
            String address,
            @JsonPropertyDescription("Public club page") String url) {}

    public record Clubs(int count, List<Club> clubs) {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Course(
            @JsonPropertyDescription("Course name, e.g. ZUMBA") String title,
            @JsonPropertyDescription("Local date, yyyy-MM-dd") String date,
            @JsonPropertyDescription("Local day of week, e.g. MONDAY") String dayOfWeek,
            @JsonPropertyDescription("Local start time, HH:mm") String start,
            @JsonPropertyDescription("Local end time, HH:mm") String end,
            @JsonPropertyDescription("Whether the class can be booked") boolean bookable) {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    public record Courses(
            Club club,
            @JsonPropertyDescription("Requested day, yyyy-MM-dd; absent when all published days are returned")
                    String date,
            int count,
            List<Course> courses,
            @JsonPropertyDescription("Why the list may be empty or partial") String note) {}
}
