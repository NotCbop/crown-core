package com.github.NGoedix.videoplayer.team;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.HudLayout;
import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.CrownState.Phase;
import com.github.NGoedix.videoplayer.state.CrownState.Player;
import com.github.NGoedix.videoplayer.state.CrownState.Status;
import com.github.NGoedix.videoplayer.state.CrownState.Team;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The team at the edge of the screen: a stack of faces with their hearts, or one compact line of them. */
final class TeamPiece extends HudPiece {

    static final int FACES = 0, LINE = 1;

    private static final int PITCH = MateArt.FRAME + 3;
    private static final int TEAM_SIZE = 4;
    /** Not drawn for this long means it comes back as something new. */
    private static final long AWAY_MS = 1500;

    private final List<Mate> mates = new ArrayList<>();
    private final Motion.Glide hearts = new Motion.Glide(420f, 1f);
    private List<Mate> samples;
    private String team = "";
    private int teamRgb;
    private boolean onTeam;
    private boolean anyonePlaying;
    private boolean allowed = true;
    private int style;
    private long drawnAt;

    TeamPiece() {
        super("team", "Team panel");
    }

    // ---- who ----

    /** Takes the newest player list. Without a team the last one stays, so that the panel can leave the screen whole. */
    void sync() {
        Team mine = CrownState.myTeam();
        boolean back = !onTeam;
        onTeam = mine != null;
        if (!onTeam) return;
        long now = Motion.now();
        if (back || !mine.id().equals(team)) mates.clear();
        team = mine.id();
        teamRgb = mine.rgb();
        for (Mate m : mates) m.leaving = true;
        anyonePlaying = false;
        for (Player p : mine.players()) {
            if (p.status() != Status.SPECTATING && p.status() != Status.OFFLINE) anyonePlaying = true;
            if (p.isMe() && !CrownConfig.teamHudMe.get()) continue;
            Mate m = find(p.id());
            if (m == null) mates.add(new Mate(p, present(), now));
            else m.update(p, now);
        }
    }

    /** Starts from nothing, for the next demo scene. */
    void forget() {
        mates.clear();
        onTeam = false;
    }

    private Mate find(UUID id) {
        for (Mate m : mates) if (m.who.id().equals(id)) return m;
        return null;
    }

    private int present() {
        int n = 0;
        for (Mate m : mates) if (!m.leaving) n++;
        return n;
    }

    @Override
    public boolean wanted() {
        Phase phase = CrownState.phase();
        return CrownConfig.teamHud.get() && TeamPanel.rules().show() && onTeam && anyonePlaying && !mates.isEmpty()
                && phase.inGame() && phase != Phase.RESULTS;
    }

    // ---- size and place ----

    @Override
    public float defaultY() {
        return 0.42f;
    }

    @Override
    public int width() {
        return style() == LINE ? MateArt.lineWidth(rows()) : MateArt.WIDTH;
    }

    @Override
    public int height() {
        return style() == LINE ? MateArt.FRAME + 8 : rows() * PITCH - 3;
    }

    /** While it leaves without a team, the panel keeps the look it had. */
    private int style() {
        if (onTeam || mates.isEmpty() || Hud.editing) style = TeamPanel.style();
        return style;
    }

    private int rows() {
        int n = present();
        return n == 0 ? TEAM_SIZE - 1 : n;
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics g, float alpha, long now) {
        if (now - drawnAt > AWAY_MS) welcome(now);
        drawnAt = now;
        if (onTeam) allowed = TeamPanel.rules().hearts();
        for (Mate m : mates) {
            if (onTeam) look(m, now);
            m.animate(allowed, now);
        }
        mates.removeIf(m -> m.leaving && m.stay.get() < 0.03f);
        paint(g, mates, teamRgb, allowed, alpha, now);
    }

    @Override
    public void renderPreview(GuiGraphics g, float alpha, long now) {
        if (onTeam && !mates.isEmpty()) {
            render(g, alpha, now);
            return;
        }
        if (samples == null) samples = samples(now);
        for (Mate m : samples) m.animate(true, now);
        paint(g, samples, Teams.look("blue").rgb(), true, alpha, now);
    }

    private void paint(GuiGraphics g, List<Mate> list, int rgb, boolean withHearts, float alpha, long now) {
        boolean flip = HudLayout.of(this).x > 0.5f;
        MateArt art = new MateArt(g, rgb, flip, now);
        float room = hearts.to(withHearts ? 1f : 0f);
        if (style() == LINE) line(g, art, list, rgb, room, flip, alpha, now);
        else stack(g, art, list, flip, alpha, now);
    }

    private void stack(GuiGraphics g, MateArt art, List<Mate> list, boolean flip, float alpha, long now) {
        int seat = 0;
        for (Mate m : list) {
            float y = m.seat.to(seat);
            float p = MateArt.entrance(m, seat, now) * m.stay.get();
            // Somebody who is out sinks back into the edge of the screen.
            float back = Motion.reduced() ? 0f : (1f - p) * 12f;
            back += m.out.get() * 4f;
            g.pose().pushMatrix();
            g.pose().translate(flip ? back : -back, y * PITCH);
            art.row(m, alpha * p * (1f - 0.12f * m.out.get()));
            g.pose().popMatrix();
            if (!m.leaving) seat++;
        }
    }

    private void line(GuiGraphics g, MateArt art, List<Mate> list, int rgb, float room, boolean flip, float alpha, long now) {
        MateArt.rail(g, MateArt.lineWidth(rows()), rgb, room, flip, alpha);
        int seat = 0;
        for (Mate m : list) {
            float x = (flip ? 9 : 2) + m.seat.to(seat) * MateArt.CELL;
            float p = MateArt.entrance(m, seat, now) * m.stay.get();
            g.pose().pushMatrix();
            g.pose().translate(x, 0f);
            art.cell(m, 0, room, alpha * p);
            g.pose().popMatrix();
            if (!m.leaving) seat++;
        }
    }

    /** Names are out for a moment when the panel arrives, so that everyone knows which face is whose. */
    private void welcome(long now) {
        for (Mate m : mates) {
            m.bornAt = now;
            m.hello(now);
        }
    }

    // ---- what is known ----

    /** The server's word on their hearts; what this client sees only fills in where the server allows hearts at all. */
    private void look(Mate m, long now) {
        m.metres = -1;
        if (m.who.status() != Status.ALIVE) return;
        LivingEntity body = inSight(m.who.id());
        if (allowed) {
            CrownState.Vital v = CrownState.vital(m.who.id());
            if (v != null) m.vitals(v.health(), v.max(), v.absorption(), v.extra(), now);
            else if (body != null) m.vitals(body.getHealth(), body.getMaxHealth(), body.getAbsorptionAmount(), "", now);
        } else {
            m.extra = CrownState.word(m.who.id());
        }
        if (TeamPanel.rules().distance() && body != null && !m.who.isMe()) point(m, body);
    }

    private static LivingEntity inSight(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        return mc.level.getEntity(id) instanceof LivingEntity e && !e.isInvisibleTo(mc.player) ? e : null;
    }

    private static void point(Mate m, LivingEntity body) {
        var me = Minecraft.getInstance().player;
        double dx = body.getX() - me.getX(), dz = body.getZ() - me.getZ();
        m.metres = (int) Math.round(Math.sqrt(me.distanceToSqr(body)));
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        m.bearing = Mth.wrapDegrees(yaw - me.getYRot()) * Mth.DEG_TO_RAD;
    }

    /** Made-up teammates for the layout editor when no game is on. */
    private static List<Mate> samples(long now) {
        String[] names = {"Quillon", "dustbunny", "Ottoline"};
        float[] health = {20f, 11f, 5f};
        List<Mate> list = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            Player p = new Player(new UUID(0L, i + 1L), names[i], "blue", 0, 0, 0, 0, 0, Status.ALIVE);
            Mate m = new Mate(p, i, now);
            m.vitals(health[i], 20f, 0f, "", now);
            list.add(m);
        }
        return list;
    }
}
