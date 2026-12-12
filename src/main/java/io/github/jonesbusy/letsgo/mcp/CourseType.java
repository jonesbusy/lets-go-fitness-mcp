package io.github.jonesbusy.letsgo.mcp;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Group classes known to the network: the site's course catalog ({@code allStrapiCourse}) plus titles seen in several
 * club schedules (December 2026). Clubs spell titles freely, so a schedule title maps to the type whose alias is the
 * longest word sequence it contains ("BODY PUMP HEAVY" is BODYPUMP, "HIIT BOXING" is HIIT_BOXING, not HIIT).
 */
public enum CourseType {
    ABDOS("abdos"),
    AQUACYCLING("aquacycling"),
    AQUAGYM("aquagym"),
    BODY_POSTURAL("body postural"),
    BODYATTACK("bodyattack", "body attack"),
    BODYBALANCE("bodybalance", "body balance"),
    BODYCOMBAT("bodycombat", "body combat"),
    BODYJAM("bodyjam", "body jam"),
    BODYPUMP("bodypump", "body pump"),
    BODYSCULPT("bodysculpt", "body sculpt"),
    BODYSTEP("bodystep", "body step"),
    CAF("caf"),
    CARDIO_DANCE("cardio dance"),
    CIRCUIT_TRAINING("circuit training"),
    CONDITIONING("conditioning"),
    CROSS_COMBAT("cross combat"),
    CROSS_TRAINING("cross training"),
    FAT_BURNER("fat burner"),
    FITBALL("fitball"),
    GO_FAST("go fast"),
    GO_FURY("go fury"),
    GO_OUTDOOR("go outdoor"),
    GO_SHAPE("go shape"),
    GOROX("gorox", "go rox"),
    GRIT_ATHLETIC("grit athletic"),
    GRIT_CARDIO("grit cardio"),
    GRIT_STRENGTH("grit strength"),
    GYM_DOS("gym dos"),
    HIIT("hiit"),
    HIIT_BOXING("hiit boxing"),
    HYROX("hyrox"),
    KETTLEBELL("kettlebell"),
    KICKBOXING("kickboxing", "kick boxing"),
    LES_MILLS_CORE("les mills core"),
    LES_MILLS_SPRINT("les mills sprint"),
    LM_DANCE("lm dance"),
    MOBILITY("mobility", "mobilite"),
    PILATES("pilates"),
    PILOXING("piloxing"),
    PUMP("pump"),
    RPM("rpm"),
    SENIOR_FIT("senior fit"),
    SHBAM("sh bam", "shbam"),
    SPINNING("spinning"),
    STEP("step"),
    STRETCHING("stretching"),
    TAE_BO("tae bo"),
    TAI_CHI("tai chi"),
    THE_TRIP("the trip"),
    TRX("trx"),
    YOGA("yoga"),
    ZUMBA("zumba");

    private final List<String> aliases;

    CourseType(String... aliases) {
        this.aliases = List.of(aliases);
    }

    /** The type of a schedule title, if any. */
    static Optional<CourseType> of(String title) {
        String words = " " + words(title) + " ";
        String compact = words.replace(" ", "");
        CourseType best = null;
        int bestLength = 0;
        for (CourseType type : values()) {
            for (String alias : type.aliases) {
                boolean hit = words.contains(" " + alias + " ") || compact.equals(alias.replace(" ", ""));
                if (hit && alias.length() > bestLength) {
                    best = type;
                    bestLength = alias.length();
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /** Lower-case ASCII words: accents, symbols such as ™ and punctuation removed. */
    private static String words(String s) {
        return Arrays.stream(LetsGoTools.normalize(s).split("[^a-z0-9]+"))
                .filter(w -> !w.isEmpty())
                .reduce((a, b) -> a + " " + b)
                .orElse("");
    }
}
