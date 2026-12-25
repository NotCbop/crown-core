package com.github.NGoedix.videoplayer.replay.format;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Everything about a replay a list wants to show. Stored in front of the recording so lists never read that. */
public final class ReplayHeader {

    /** More players, teams or marks than any recording has; the screens walk these lists every frame. */
    private static final int MAX_LIST = 5000;

    public UUID id = UUID.randomUUID();
    /** What the player renamed it to, "" for "use the game's name". */
    public String title = "";
    public String game = "";
    public String gameName = "";
    public String event = "";
    /** Which game of the event, 1-based, and how many there were; 0 when unknown. */
    public int number, of;
    public String map = "";
    /** Epoch milliseconds. */
    public long startedAt;
    /** 20 per second; valid ticks are 0 to {@code ticks - 1}. */
    public int ticks;
    /** Where the recording player stood when it began. */
    public double originX, originY, originZ;
    public String dimension = "";
    public int minY, height;
    public List<Actor> actors = new ArrayList<>();
    public List<TeamInfo> teams = new ArrayList<>();
    /** In order of tick. */
    public List<Mark> marks = new ArrayList<>();
    /** Your team's place in this game, 0 when unknown. */
    public int myPlace;
    public boolean starred;
    public int dataVersion;
    public String modVersion = "";
    /** The player who recorded it. */
    public UUID self;

    /**
     * @param index   also the index of its {@link Track} in {@link Replay#tracks}
     * @param skin    the "textures" property of the profile, "" when unknown; {@code skinSignature} goes with it
     */
    public record Actor(int index, UUID id, String name, String team, int rgb, String skin, String skinSignature) {
        public Actor(int index, UUID id, String name, String team, int rgb) {
            this(index, id, name, team, rgb, "", "");
        }
    }

    /** {@code coins} and {@code place} are those of this game, not of the event; place 0 when they were kept secret. */
    public record TeamInfo(String id, String name, int rgb, long coins, int place) {}

    /**
     * Something worth jumping to.
     *
     * @param kind  one of the constants below
     * @param actor whom it is about (the victim of a kill), {@code other} the second player (the killer); -1 for nobody
     */
    public record Mark(int tick, String kind, int actor, int other, String text) {
        public static final String KILL = "kill", OUT = "out", ROUND = "round", START = "start", END = "end",
                MOMENT = "moment", CHECKPOINT = "checkpoint", CHAT = "chat";
    }

    public Actor actor(int index) {
        return index < 0 || index >= actors.size() ? null : actors.get(index);
    }

    public Actor actor(UUID id) {
        for (Actor a : actors) if (a.id().equals(id)) return a;
        return null;
    }

    public TeamInfo team(String id) {
        for (TeamInfo t : teams) if (t.id().equals(id)) return t;
        return null;
    }

    public String shownTitle() {
        return title.isBlank() ? gameName : title;
    }

    public int seconds() {
        return ticks / 20;
    }

    /** A file written by hand or by another version may leave fields out; nobody else should have to care. */
    void fill() {
        ticks = Math.clamp(ticks, 0, Samples.MAX_ROWS);
        originX = near(originX, 3e7);
        originY = near(originY, 4096);
        originZ = near(originZ, 3e7);
        // What the game itself accepts as a world.
        if (height < 16 || height > 4064 || height % 16 != 0 || minY < -2032 || minY % 16 != 0 || minY + height > 2032) {
            minY = -64;
            height = 384;
        }
        if (id == null) id = UUID.randomUUID();
        if (title == null) title = "";
        if (game == null) game = "";
        if (gameName == null) gameName = game;
        if (event == null) event = "";
        if (map == null) map = "";
        if (dimension == null) dimension = "";
        if (modVersion == null) modVersion = "";
        actors = clean(actors);
        teams = clean(teams);
        marks = clean(marks);
        // Everything looks players up by where they stand in the list, whatever number a file gives them.
        int[] next = {0};
        actors.replaceAll(a -> new Actor(next[0]++, a.id() == null ? new UUID(0, a.index()) : a.id(), or(a.name(), "?"), or(a.team(), ""),
                a.rgb(), or(a.skin(), ""), or(a.skinSignature(), "")));
        teams.replaceAll(t -> new TeamInfo(or(t.id(), ""), or(t.name(), ""), t.rgb(), t.coins(), t.place()));
        marks.replaceAll(m -> new Mark(m.tick(), or(m.kind(), ""), m.actor(), m.other(), or(m.text(), "")));
        marks.sort(Comparator.comparingInt(Mark::tick));
    }

    private static <T> List<T> clean(List<T> list) {
        List<T> out = new ArrayList<>();
        if (list != null) for (T t : list) if (t != null && out.size() < MAX_LIST) out.add(t);
        return out;
    }

    private static double near(double v, double most) {
        return Double.isFinite(v) ? Math.clamp(v, -most, most) : 0;
    }

    private static String or(String s, String fallback) {
        return s == null ? fallback : s;
    }
}
