package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;
import java.util.UUID;

/** Ace Race: the circuit from above, your lap against your best one and your speed. */
public final class AceRaceHud extends GameHud {

    public AceRaceHud() {
        super("ar");
    }

    @Override
    public List<HudPiece> pieces() {
        AceRaceFeed race = newFeed();
        CrownState.listen(race);
        scene("start", "Ace Race, before the start", -5f);
        scene("end", "Ace Race, over the line", AceRaceDemo.nearTheEnd());
        return List.of(new Track(race));
    }

    private static AceRaceFeed newFeed() {
        return new AceRaceFeed(AceRacePanel.MAP_WIDTH, AceRacePanel.MAP_HEIGHT);
    }

    private static void scene(String id, String title, float at) {
        Scenes.add("hud.ar." + id, title, () -> {
            AceRaceDemo.beginAt(at);
            Demo.start("ar");
        });
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        AceRaceDemo.fill(g, players, t);
    }

    private final class Track extends Piece {

        private final AceRaceFeed race;
        private final AceRacePanel panel = new AceRacePanel();
        /** The layout editor's pretend data reaches no listener, so its picture has a race of its own. */
        private final AceRaceFeed previewRace = newFeed();
        private final AceRacePanel previewPanel = new AceRacePanel();
        private GameData previewed;

        Track(AceRaceFeed race) {
            super("track", "Ace Race track");
            this.race = race;
        }

        @Override
        public int width() {
            return AceRacePanel.WIDTH;
        }

        @Override
        public int height() {
            return AceRacePanel.HEIGHT;
        }

        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        @Override
        public boolean wanted() {
            return super.wanted() && race.track() != null && runner(race) != null;
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            draw(g, race, panel, alpha, now);
        }

        @Override
        public void renderPreview(GuiGraphics g, float alpha, long now) {
            if (previewed != data()) {
                previewed = data();
                previewRace.onGame(GameData.EMPTY, previewed);
            }
            draw(g, previewRace, previewPanel, alpha, now);
        }

        private void draw(GuiGraphics g, AceRaceFeed race, AceRacePanel panel, float alpha, long now) {
            AceRaceRunner runner = runner(race);
            if (race.track() == null || runner == null) return;
            for (AceRaceRunner r : race.runners()) r.follow(seenAt(race, r), race.track().corners, now);
            panel.draw(g, race, runner, pace(race, runner, now), alpha, now);
        }

        /** You or whoever you watch; staff who fly around get the leader, unless the order is a secret. */
        private AceRaceRunner runner(AceRaceFeed race) {
            AceRaceRunner r = race.runner(Spectate.subject());
            return r != null || CrownState.hideScores() ? r : race.leader();
        }

        /** Players the client has in its world are placed by where they really are, the others by the server's word. */
        private float seenAt(AceRaceFeed race, AceRaceRunner r) {
            if (Demo.active() || !race.racing() || r.finished()) return -1f;
            AbstractClientPlayer p = entity(r.id);
            return p == null ? -1f : race.track().locate(p.getX(), p.getZ(), race.track().legStart(r.next), race.track().legEnd(r.next));
        }

        /** Blocks a second, or -1 out of sight. Being put back to a checkpoint is no speed. */
        private static float pace(AceRaceFeed race, AceRaceRunner r, long now) {
            if (Demo.active()) return race.racing() ? 21f + 11f * (float) Math.sin(now / 1900.0) + 3f * (float) Math.sin(now / 610.0) : 0f;
            AbstractClientPlayer p = entity(r.id);
            if (p == null) return -1f;
            double pace = p.position().distanceTo(new Vec3(p.xo, p.yo, p.zo)) * 20;
            return pace > 120 ? 0f : (float) pace;
        }

        private static AbstractClientPlayer entity(UUID id) {
            Minecraft mc = Minecraft.getInstance();
            return mc.level != null && mc.level.getPlayerByUUID(id) instanceof AbstractClientPlayer p ? p : null;
        }
    }
}
