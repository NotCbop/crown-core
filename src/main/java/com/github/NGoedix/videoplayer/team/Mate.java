package com.github.NGoedix.videoplayer.team;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState.Player;
import com.github.NGoedix.videoplayer.state.CrownState.Status;

/** One teammate on the panel: what we know about them and how far each of their animations has got. */
final class Mate {

    /** Why a name tab slides out. A later one of these may cut an earlier one short, not the other way round. */
    enum Note { HELLO, BACK, HURT, KILL, LOW, DONE, LEFT, OUT }

    /** At or below this many health points (three hearts) somebody needs help. */
    private static final float LOW = 6f;
    /** Losing this much in a short time is worth a name; a scratch is not. */
    private static final float HARD_HIT = 4f;
    private static final long HIT_WINDOW_MS = 1500;
    /** The news that somebody is out can be this much later than their last heart. */
    private static final long NEWS_MS = 900;
    /** How long the lost part stays lit before it drains. */
    private static final long LOSS_HOLD_MS = 260;

    Player who;
    boolean leaving;

    /** Health points as told, and the most they can have now. */
    float health = 20f, max = 20f, gold;
    String extra = "";
    /** Whole metres, or -1 while they are out of sight or the server does not allow it. */
    int metres = -1;
    /** Radians clockwise from straight ahead. */
    float bearing;

    long bornAt;
    long hurtAt = -10_000;
    Note note = Note.HELLO;
    int noteCount;
    private long noteAt = -10_000, noteUntil;
    private float recentLoss;
    private long diedAt = -10_000;
    private boolean fresh = true;

    final Motion.Glide seat;
    final Motion.Glide stay = new Motion.Glide(320f, 1f);
    final Motion.Glide fill = new Motion.Glide(420f, 20f);
    final Motion.Glide trail = new Motion.Glide(420f, 20f);
    final Motion.Glide room = new Motion.Glide(420f, 20f);
    final Motion.Glide goldFill = new Motion.Glide(420f, 0f);
    final Motion.Glide gauge = new Motion.Glide(420f, 0f);
    final Motion.Glide out = new Motion.Glide(620f, 0f);
    final Motion.Glide low = new Motion.Glide(420f, 0f);
    final Motion.Glide ice = new Motion.Glide(420f, 0f);
    final Motion.Glide tab = new Motion.Glide(420f, 0f);
    final Motion.Glide tabWidth = new Motion.Glide(300f);
    final Motion.Glide chip = new Motion.Glide(420f, 0f);

    Mate(Player who, int seat, long bornAt) {
        this.who = who;
        this.bornAt = bornAt;
        this.seat = new Motion.Glide(420f, seat);
        out.snap(gone(who.status()) ? 1f : 0f);
        hello(bornAt);
    }

    /** The newest player list has them in it. */
    void update(Player now, long time) {
        Player was = who;
        who = now;
        leaving = false;
        if (was.status() != now.status()) {
            switch (now.status()) {
                case OUT -> say(Note.OUT, 0, time, 3200);
                case OFFLINE -> say(Note.LEFT, 0, time, 3200);
                case DONE -> say(Note.DONE, 0, time, 3200);
                case ALIVE -> {
                    // The skull of a moment ago is no longer true.
                    noteUntil = 0;
                    say(Note.BACK, 0, time, 2200);
                }
                default -> { }
            }
        }
        if (now.kills() > was.kills()) say(Note.KILL, now.kills(), time, 2600);
    }

    /** Shows the name for a while, whatever the tab was saying. */
    void hello(long time) {
        noteUntil = 0;
        say(Note.HELLO, 0, time, 4200);
    }

    private void say(Note what, int count, long time, long duration) {
        if (time < noteUntil && what.ordinal() < note.ordinal() && time - noteAt < 1400) return;
        note = what;
        noteCount = count;
        noteAt = time;
        noteUntil = time + duration;
    }

    /** Their hearts of this moment, from the server or from what is in sight. */
    void vitals(float health, float max, float gold, String extra, long time) {
        // Their body is healed up again as a spectator, often before the news that they are out: the bar stays empty.
        if (health > 0f && (gone(who.status()) || !fresh && this.health <= 0f && time - diedAt < NEWS_MS)) {
            health = 0f;
            gold = 0f;
        }
        if (health <= 0f && this.health > 0f) diedAt = time;
        max = Math.max(1f, max);
        health = Math.max(0f, Math.min(max, health));
        float was = this.health;
        this.health = health;
        this.max = max;
        this.gold = Math.max(0f, gold);
        this.extra = extra;
        if (fresh) {
            fresh = false;
            fill.snap(health);
            trail.snap(health);
            room.snap(max);
            goldFill.snap(this.gold);
            return;
        }
        if (health < was) hit(was - health, was, time);
    }

    private void hit(float loss, float was, long time) {
        recentLoss = time - hurtAt < HIT_WINDOW_MS ? recentLoss + loss : loss;
        hurtAt = time;
        fill.snap(health);
        if (health <= LOW && was > LOW) say(Note.LOW, 0, time, 3200);
        else if (recentLoss >= HARD_HIT) say(Note.HURT, 0, time, 2200);
    }

    /** Moves everything one frame on. */
    void animate(boolean hearts, long time) {
        boolean playing = who.status() == Status.ALIVE;
        if (!playing) {
            fresh = true;
            extra = "";
        }
        boolean gaugeUp = hearts && playing;
        stay.to(leaving ? 0f : 1f);
        fill.to(health);
        if (time - hurtAt < LOSS_HOLD_MS) trail.snap(Math.max(trail.get(), health));
        else trail.to(health);
        room.to(max);
        goldFill.to(gold);
        gauge.to(gaugeUp ? 1f : 0f);
        out.to(gone(who.status()) ? 1f : 0f);
        low.to(gaugeUp && health + gold <= LOW ? 1f : 0f);
        ice.to(gaugeUp && frozen() ? 1f : 0f);
        tab.to(time < noteUntil ? 1f : 0f);
        chip.to(time >= noteUntil && playing && (metres >= 0 || !extra.isEmpty()) ? 1f : 0f);
    }

    /** The server's words for it are "frozen", "frozen 40%" and "warming 40%". */
    boolean frozen() {
        return extra.startsWith("frozen") || extra.startsWith("warming");
    }

    /** 1 right after a hit, 0 a moment later. */
    float flash(long time) {
        return 1f - Ink.clamp01((time - hurtAt) / 320f);
    }

    static boolean gone(Status s) {
        return s == Status.OUT || s == Status.SPECTATING || s == Status.OFFLINE;
    }
}
