---
name: lets-go-fitness
description: Plan a group class at a Lets Go Fitness club in Switzerland with the lets-go-fitness MCP tools. Use when the user asks which classes a club offers, when a class takes place, or where to do a given class on a given day near a club.
license: Apache-2.0
---

# Lets Go Fitness classes

Answer questions about the public group class schedule of Lets Go Fitness clubs (Switzerland) with three read-only tools. Not affiliated with Lets Go Fitness.

## Pick the tool

| User asks | Tool |
|---|---|
| "Which clubs are in Lausanne?", "Is there a club in Nyon?" | `list_clubs` with `query` |
| "What's on at Préverenges tomorrow?" | `list_courses` with `club` and `day` |
| "Where can I do ZUMBA on Wednesday near Préverenges?" | `find_course` with `club`, `course` and `day` |

## Arguments

- `club`: a club name, city or slug, accent and case-insensitive (`Préverenges`, `nyon`, `lausanne-flon`). An ambiguous value (`lausanne`) returns an error listing the slugs: pick one, or ask the user if the choice matters.
- `day`: `yyyy-MM-dd`, `today`, `tomorrow`, or a weekday name in English, French or German. A weekday name means that day of the **current Monday-Sunday week**, even if it already passed. For "next Wednesday", compute the date and pass `yyyy-MM-dd`. Only the current week up to today + 7 days can be answered (Europe/Zurich time).
- `course` (`find_course` only): an enum value such as `ZUMBA`, `BODYPUMP`, `PILATES`, `YOGA`, `SPINNING`. Map the user's words to the closest value: "spin" is `SPINNING`, "body pump" is `BODYPUMP`, "Hyrox" is `HYROX`. Club spellings ("BODY PUMP HEAVY", "Power Yoga") are matched to the enum by the server.

## Workflow: where to go for a class

1. If the user gave no starting club, ask where they are, or call `list_clubs` with their city.
2. Call `find_course` with the club, the course and the day.
3. Answer with the nearest match first: club name, distance in km, start and end time. Mention the club page `url` for booking.
4. If `count` is 0, say so, then offer another day (call `find_course` without `day` to see the days it runs) or another starting club. `find_course` only searches the club and the three nearby clubs the site lists.

## Read the result carefully

- `note` explains empty or partial results: a nearby club that could not be read, or a day **derived from the recurring weekly schedule** because it is not published yet. Tell the user when times are derived, as they may change.
- `bookable: false` means the class cannot be booked online.
- Times are local (Europe/Zurich).
