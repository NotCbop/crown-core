package com.github.NGoedix.videoplayer.records;

import java.util.Random;

/** A made-up season for the demo scenes. It lives in memory only. */
final class SampleShelf {

    private static final long DAY = 86_400_000L;

    private final Shelf shelf = new Shelf();
    private final Random random = new Random(21);
    private final long now = System.currentTimeMillis();

    private SampleShelf() {}

    static Shelf create() {
        SampleShelf s = new SampleShelf();
        s.fill();
        s.shelf.seenAt = s.now - 9 * DAY;
        return s.shelf;
    }

    private void fill() {
        game("skb", "Temples", 14, 3);
        climb("skb", "kills", "Most kills", Kind.COUNT, 2, 9, 14, "Temples", 3);
        climb("skb", "round_kills", "Most kills in a round", Kind.COUNT, 1, 5, 9, "Medieval", 3);
        climb("skb", "alive", "Longest time alive", Kind.LONGEST, 48_000, 223_000, 14, "Medieval", 10);
        game("ar", "Mushroom", 11, 10);
        climb("ar", "lap.mushroom", "Fastest lap on Mushroom", Kind.FASTEST, 58_400, 41_260, 11, "Mushroom", 10);
        climb("ar", "race.mushroom", "Fastest race on Mushroom", Kind.FASTEST, 189_300, 131_900, 11, "Mushroom", 10);
        game("hitw", "Classic", 12, 24);
        climb("hitw", "walls", "Walls survived in a round", Kind.COUNT, 11, 46, 12, "Classic", 24);
        game("bb", "Cotton Candy", 8, 17);
        climb("bb", "kills", "Most kills", Kind.COUNT, 1, 7, 8, "Cotton Candy", 17);
        game("sg", "Highlands", 6, 31);
        climb("sg", "kills", "Most kills", Kind.COUNT, 0, 4, 6, "Highlands", 31);
        climb("sg", "alive", "Longest time alive", Kind.LONGEST, 150_000, 611_000, 6, "Highlands", 31);
        game("tgttos", "Pit", 9, 3);
        climb("tgttos", "pit", "Fastest on Pit", Kind.FASTEST, 41_000, 23_480, 9, "Pit", 3);
        climb("tgttos", "glide", "Fastest on Glide", Kind.FASTEST, 52_000, 33_910, 6, "Glide", 24);
        climb("tgttos", "boats", "Fastest on Boats", Kind.FASTEST, 39_000, 28_050, 5, "Boats", 24);
        climb("tgttos", "doors", "Fastest on Doors", Kind.FASTEST, 61_000, 47_330, 4, "Doors", 60);
        game("gr", "", 7, 45);
        climb("gr", "room", "Fastest room", Kind.FASTEST, 48_000, 17_650, 7, "", 45);
        climb("pkt", "tags", "Most tags", Kind.COUNT, 1, 6, 5, "Blossom", 80);
        climb("bm", "coins", "Most coins", Kind.COUNT, 184, 184, 1, "", 52);
        climb("md", "kills", "Most kills", Kind.COUNT, 1, 3, 4, "Foundry", 66);
        climb("md", "coins", "Most coins", Kind.COUNT, 90, 265, 4, "Foundry", 66);
    }

    private void game(String id, String map, int runs, int bestDaysAgo) {
        climb(id, Wording.COINS, "Most coins", Kind.COUNT, 90, 260 + random.nextInt(190), runs, map, bestDaysAgo);
        climb(id, Wording.PLACE, "Best place", Kind.PLACE, 27, 1 + random.nextInt(9), runs, map, bestDaysAgo);
        climb(id, Wording.TEAM_PLACE, "Best team place", Kind.PLACE, 8, 1 + random.nextInt(4), runs, map, bestDaysAgo + 7);
    }

    /** Results that wander from {@code from} to a best at {@code to}, with a bad day here and there. */
    private void climb(String game, String measure, String label, Kind kind, long from, long to, int runs, String map, int bestDaysAgo) {
        int bestRun = Math.max(0, runs - 2);
        for (int i = 0; i < runs; i++) {
            float t = bestRun == 0 ? 1f : Math.min(1f, i / (float) bestRun);
            t = i == bestRun ? 1f : t * (0.35f + 0.55f * random.nextFloat());
            long value = Math.round(from + (to - from) * (double) t);
            long at = now - (bestDaysAgo + (bestRun - i) * 7L) * DAY;
            shelf.put(game, measure, label, kind, new Mark(value, Math.min(at, now), "Crown Championship " + Math.max(1, 9 - (runs - i) / 2),
                    map, "sample#" + i), 0);
        }
    }
}
