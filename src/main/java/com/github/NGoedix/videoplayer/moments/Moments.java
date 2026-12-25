package com.github.NGoedix.videoplayer.moments;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.recap.Recap;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Team wipes, clutches, last one standing: a short ribbon under the boss bars. One is on screen at a time; the others
 * wait, the ones about your own team in front.
 */
public final class Moments {

    static final long OPEN = 460, HOLD = 2600, FOLD = 260;
    /** With somebody waiting each one stays only this long. */
    private static final long HOLD_BUSY = 1500, HOLD_CUT = 700;
    private static final int MAX_WAITING = 4;
    /** Older news than this is no longer news. */
    private static final long STALE = 12_000;
    /** The server and a game's own HUD can report the same thing a moment apart. */
    private static final long SAME_NEWS = 5_000;
    /** Own last stand: interrupts whatever is on. */
    private static final int URGENT = 18;

    private static final List<Moment> WAITING = new ArrayList<>();
    private static Moment current;
    /** The one shown last, whether it is still on or not. */
    private static Moment latest;
    private static long shownAt;
    /** When the current one starts to fold. */
    private static long foldAt;

    private Moments() {}

    public static void register() {
        Hud.add(new MomentPiece());
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onShot(String topic, JsonObject data) {
                if (topic.equals("moment")) receive(new GameData.Bag(data));
            }

            @Override
            public void onClear() {
                clear();
            }
        });
        MomentScenes.register();
    }

    /**
     * Shows a moment.
     *
     * @param type  team_wipe, last_standing, clutch, flawless, overtake, personal_best or round_win
     * @param title short and in sentence case, e.g. "Blue Bats wiped out"
     * @param text  one quiet line under it, may be empty
     * @param team  whose colour it wears, or null
     */
    public static void show(String type, String title, String text, CrownState.Team team) {
        Moment.Kind kind = Moment.Kind.of(type);
        if (kind == null) return;
        boolean own = kind == Moment.Kind.PERSONAL_BEST;
        add(kind, team, null, own ? CrownState.selfId() : null, "", title, text, 0);
    }

    /** {@code {type,team,player,name,title,text,value,to,other}} from the plugin; everything but type may be missing. */
    private static void receive(GameData.Bag b) {
        Moment.Kind kind = Moment.Kind.of(b.s("type", ""));
        if (kind == null) return;
        UUID player = null;
        try {
            if (b.has("player")) player = UUID.fromString(b.s("player", ""));
        } catch (IllegalArgumentException ignored) {
            // told by name only
        }
        add(kind, CrownState.team(b.s("team", "")), CrownState.team(b.s("other", "")), player, b.s("name", ""),
                b.s("title", ""), b.s("text", ""), b.i("value", 0));
    }

    private static void add(Moment.Kind kind, CrownState.Team team, CrownState.Team other, UUID player, String name,
                            String title, String text, int value) {
        if (!CrownConfig.moments.get()) return;
        if (kind == Moment.Kind.OVERTAKE && CrownState.hideScores()) return;
        boolean me = player != null && player.equals(CrownState.selfId());
        boolean big = me && (kind == Moment.Kind.LAST_STANDING || kind == Moment.Kind.CLUTCH);
        if (title.isBlank()) title = fallback(kind, team, name, me);
        CrownState.Team own = CrownState.myTeam();
        boolean mine = me || own != null && team != null && own.id().equals(team.id());
        Moment m = new Moment(kind, team, other, player, name, disguise(title), disguise(text), value,
                faces(kind, team, player), big, kind.rank + (mine ? 10 : 0), Motion.now());
        Minecraft.getInstance().execute(() -> enqueue(m));
    }

    private static String fallback(Moment.Kind kind, CrownState.Team team, String name, boolean me) {
        String who = me ? "You" : !name.isBlank() ? name : team != null ? team.name() : "";
        return switch (kind) {
            case TEAM_WIPE -> (team == null ? "A team" : team.name()) + (team == null ? " is out" : " are out");
            case LAST_STANDING -> "Last one left";
            case CLUTCH -> who.isEmpty() ? "What a finish" : who + " clutched it";
            case FLAWLESS -> "Nobody lost";
            case ROUND_WIN -> team == null ? "Round won" : team.name() + " win";
            case PERSONAL_BEST -> "New personal best";
            case OVERTAKE -> "Moved up a place";
        };
    }

    /** In streamer mode the other players' names must not come in through the back door of a sentence. */
    private static String disguise(String s) {
        if (!CrownConfig.streamer.get() || !CrownConfig.streamerNames.get()) return s;
        for (CrownState.Player p : CrownState.players().values()) {
            if (!s.contains(p.name())) continue;
            s = s.replaceAll("(?<![A-Za-z0-9_])" + Pattern.quote(p.name()) + "(?![A-Za-z0-9_])", Matcher.quoteReplacement(p.shownName()));
        }
        return s;
    }

    private static List<Moment.Face> faces(Moment.Kind kind, CrownState.Team team, UUID hero) {
        if (team == null || kind != Moment.Kind.LAST_STANDING && kind != Moment.Kind.FLAWLESS) return List.of();
        List<Moment.Face> out = new ArrayList<>();
        for (CrownState.Player p : team.players()) {
            boolean standing = kind == Moment.Kind.FLAWLESS || p.id().equals(hero);
            Moment.Face face = new Moment.Face(p.id(), p.name(), standing);
            if (p.id().equals(hero)) out.addFirst(face);
            else out.add(face);
        }
        return List.copyOf(out.size() > 4 ? out.subList(0, 4) : out);
    }

    // ---- the queue ----

    private static void enqueue(Moment m) {
        if (latest != null && m.kind() == latest.kind() && m.kind() != Moment.Kind.PERSONAL_BEST && m.team() != null
                && sameTeam(m, latest) && m.at() - latest.at() < SAME_NEWS) return;
        WAITING.removeIf(w -> w.kind() == m.kind() && sameTeam(w, m));
        WAITING.add(m);
        WAITING.sort(Comparator.comparingInt(Moment::priority).reversed().thenComparingLong(Moment::at));
        if (WAITING.size() > MAX_WAITING) collapse();
        if (current == null) return;
        long now = Motion.now();
        boolean interrupt = m.priority() >= URGENT && m.priority() > current.priority();
        foldAt = Math.max(now, Math.min(foldAt, shownAt + OPEN + (interrupt ? HOLD_CUT : HOLD_BUSY)));
    }

    private static boolean sameTeam(Moment a, Moment b) {
        return a.team() == null ? b.team() == null : b.team() != null && a.team().id().equals(b.team().id());
    }

    /** Several teams falling at once become one ribbon; after that the least important one goes. */
    private static void collapse() {
        List<Moment> wipes = new ArrayList<>();
        for (Moment w : WAITING) if (w.kind() == Moment.Kind.TEAM_WIPE && !w.mine()) wipes.add(w);
        if (wipes.size() >= 2) {
            WAITING.removeAll(wipes);
            int teams = 0;
            for (Moment w : wipes) teams += w.team() == null ? Math.max(1, w.value()) : 1;
            Moment last = wipes.getLast();
            WAITING.add(new Moment(Moment.Kind.TEAM_WIPE, null, null, null, "", teams + " teams are out", "All within a few seconds",
                    teams, List.of(), false, last.priority(), last.at()));
        }
        while (WAITING.size() > MAX_WAITING) WAITING.removeLast();
    }

    /** Moves the show along. @return the one on screen, or null */
    static Moment current(long now) {
        if (!CrownConfig.moments.get()) clear();
        if (Recap.playing()) foldAt = Math.min(foldAt, now);
        if (current != null && now > foldAt + FOLD) current = null;
        if (current == null) {
            WAITING.removeIf(w -> now - w.at() > STALE);
            // The results take the whole width; whatever is still news afterwards comes then.
            if (WAITING.isEmpty() || Recap.playing()) return null;
            current = latest = WAITING.removeFirst();
            shownAt = now;
            foldAt = now + OPEN + (WAITING.isEmpty() ? HOLD : HOLD_BUSY);
            // News about others is quieter than your own.
            Sfx.play(current.kind().cue, 1f, CrownConfig.eventVolume.get() * (current.mine() ? 1f : 0.45f));
        }
        return current;
    }

    /** One is on screen: anything less urgent had better wait. */
    public static boolean showing() {
        return current != null && Motion.now() <= foldAt + FOLD;
    }

    static long shownAt() {
        return shownAt;
    }

    static long foldAt() {
        return foldAt;
    }

    static void clear() {
        current = latest = null;
        WAITING.clear();
    }
}
