package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Ink;

/**
 * The course as the server builds it, laid out flat: five main paths of three obstacles in a row, a bonus path of three
 * levels branching off at the crossroads before each, and three endings fanning out behind the last one.
 * {@code x} runs along the course, {@code up} away from it, both in GUI pixels.
 */
final class ParkourWarriorCourse {

    enum Kind { START, CROSSROADS, MAIN, BONUS, ENDING }

    /**
     * A place somebody can be.
     *
     * @param path main or bonus path 1-5, crossroads 1-6 (6 leads to the endings), ending 1 easy - 3 hard
     * @param step 1-3; one past an ending's last level is its frog
     */
    record Spot(Kind kind, int path, int step) {
        static final Spot START = new Spot(Kind.START, 1, 0);

        int x() {
            return switch (kind) {
                case START -> -20;
                case CROSSROADS, BONUS -> crossroadsX(path);
                case MAIN -> crossroadsX(path) + mainOffset(step);
                case ENDING -> crossroadsX(6) + endingOffset(step);
            };
        }

        int up() {
            return switch (kind) {
                case BONUS -> bonusUp(step);
                case ENDING -> laneUp(path);
                default -> 0;
            };
        }

        boolean finished() {
            return kind == Kind.ENDING && step > path;
        }

        /** Bit of this obstacle in the "cleared" numbers. */
        int bit() {
            return 1 << (path - 1) * 3 + step - 1;
        }

        /** The place behind a server level such as "m2-3", "m2-f", "b1-p", "e3-p" or "i4"; the start for anything else. */
        static Spot of(String level) {
            if (level.length() == 2 && level.charAt(0) == 'i') return new Spot(Kind.CROSSROADS, digit(level, 1, 6), 0);
            if (level.length() != 4 || level.charAt(2) != '-') return START;
            char end = level.charAt(3);
            return switch (level.charAt(0)) {
                case 'm' -> end == 'f' ? new Spot(Kind.CROSSROADS, digit(level, 1, 5) + 1, 0)
                        : new Spot(Kind.MAIN, digit(level, 1, 5), digit(level, 3, 3));
                case 'b' -> end == 'p' ? new Spot(Kind.CROSSROADS, digit(level, 1, 5), 0)
                        : new Spot(Kind.BONUS, digit(level, 1, 5), digit(level, 3, 3));
                case 'e' -> {
                    int ending = digit(level, 1, 3);
                    yield new Spot(Kind.ENDING, ending, end == 'p' ? ending + 1 : digit(level, 3, ending));
                }
                default -> START;
            };
        }

        private static int digit(String s, int at, int max) {
            return Math.max(1, Math.min(max, s.charAt(at) - '0'));
        }
    }

    /** Where the walkway from the start begins. */
    static final int FIRST_X = -64;
    static final int PITCH = 70;
    static final int LAST_X = crossroadsX(6) + endingOffset(4) + 46;
    static final String[] ENDINGS = {"Easy ending", "Medium ending", "Hard ending"};
    /** What an ending adds to the team's multiplier: -pkw_tick.sk:173-181. */
    static final String[] ENDING_GAIN = {"0.1x", "0.3x", "0.7x"};

    private ParkourWarriorCourse() {}

    static int crossroadsX(int n) {
        return (n - 1) * PITCH;
    }

    static int mainOffset(int step) {
        return 4 + step * 16;
    }

    static int bonusUp(int step) {
        return 1 + step * 11;
    }

    static int endingOffset(int step) {
        return 14 + step * 18;
    }

    static int laneUp(int ending) {
        return (ending - 1) * 16;
    }

    /** The colour of a main path's scenery. */
    static int themeRgb(String theme, int fallback) {
        return switch (theme) {
            case "Mesa" -> 0xE2743A;
            case "Farm" -> 0x5DB53C;
            case "Downtown" -> 0x7E8CB8;
            case "Candy" -> 0xF96FB4;
            case "Industrial" -> 0xC79A3E;
            default -> fallback;
        };
    }

    /** The colours the server gives easy, medium and hard levels; 0 = not known yet. */
    static int tierRgb(int tier) {
        return switch (tier) {
            case 1 -> Ink.GOOD;
            case 2 -> 0xFFD13B;
            case 3 -> Ink.BAD;
            default -> 0x8B4FD6;
        };
    }
}
