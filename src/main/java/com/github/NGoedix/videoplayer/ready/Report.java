package com.github.NGoedix.videoplayer.ready;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** One full run of the check. {@code ping} is in milliseconds, 0 when unknown. */
record Report(List<Check> checks, int ping) {

    boolean ready() {
        return count(Check.Level.FIX) == 0;
    }

    /** The event's pack is still on its way, so nobody can say yet. */
    boolean waiting() {
        return of(Check.Station.PACK).level() == Check.Level.SKIP;
    }

    /** How many problems of this weight there are. */
    int count(Check.Level level) {
        int n = 0;
        for (Check c : checks) for (Check.Fix f : c.fixes()) if (f.level() == level) n++;
        return n;
    }

    /** Every problem with its station, the ones that matter first. */
    List<Problem> problems() {
        List<Problem> out = new ArrayList<>();
        for (Check.Level level : new Check.Level[]{Check.Level.FIX, Check.Level.NOTE}) {
            for (Check c : checks) for (Check.Fix f : c.fixes()) if (f.level() == level) out.add(new Problem(c.station(), f));
        }
        return out;
    }

    record Problem(Check.Station station, Check.Fix fix) {}

    /** What the staff gets to know: no names, no files, no numbers that say anything about the computer. */
    String facts() {
        JsonObject o = new JsonObject();
        Check pack = of(Check.Station.PACK);
        o.addProperty("version", of(Check.Station.VERSION).level() != Check.Level.FIX);
        o.addProperty("pack", pack.level() != Check.Level.FIX ? "ok" : pack.value().equals(Checks.COVERED) ? "covered" : "missing");
        o.addProperty("flagged", of(Check.Station.MODS).fixes().stream().filter(f -> f.level() == Check.Level.FIX).count());
        o.addProperty("ping", ping <= 0 ? "unknown" : ping < 100 ? "good" : ping < Checks.SLOW_PING ? "fair" : "poor");
        return o.toString();
    }

    private Check of(Check.Station station) {
        return checks.get(station.ordinal());
    }
}
