package com.github.NGoedix.videoplayer.moments;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** The place on screen where moments appear: centred, a little under the server's boss bars. */
final class MomentPiece extends HudPiece {

    private static final Moment SAMPLE = new Moment(Moment.Kind.ROUND_WIN, null, null, null, "", "Blue Bats win round 2",
            "Last team standing", 0, List.of(), false, 0, 0);

    /** Made on first use: the font it measures with does not exist yet while the mod is starting. */
    private MomentRibbon ribbon;
    private Moment shown = SAMPLE;

    MomentPiece() {
        super("moments", "Crown moments");
    }

    private MomentRibbon ribbon(Moment m) {
        if (ribbon == null || shown != m) {
            shown = m;
            ribbon = new MomentRibbon(m);
        }
        return ribbon;
    }

    @Override
    public int width() {
        return ribbon(shown).width();
    }

    @Override
    public int height() {
        return ribbon(shown).height();
    }

    @Override
    public float defaultX() {
        return 0.5f;
    }

    @Override
    public float defaultY() {
        return 0.2f;
    }

    /** Also moves the queue along, because the HUD asks for the size of the new ribbon before it draws it. */
    @Override
    public boolean wanted() {
        Moment m = Moments.current(Motion.now());
        if (m != null) ribbon(m);
        return m != null;
    }

    @Override
    public void render(GuiGraphics g, float alpha, long now) {
        if (Moments.showing()) ribbon(shown).draw(g, alpha, now, Moments.shownAt(), Moments.foldAt());
    }

    @Override
    public void renderPreview(GuiGraphics g, float alpha, long now) {
        CrownState.Team mine = CrownState.myTeam();
        if (shown.at() != 0 || shown.team() != mine) {
            ribbon(new Moment(SAMPLE.kind(), mine, null, null, "", (mine == null ? "Blue Bats" : mine.name()) + " win round 2",
                    SAMPLE.text(), 0, List.of(), false, 0, 0));
        }
        ribbon(shown).draw(g, alpha, now, now - 60_000, now + 60_000);
    }
}
