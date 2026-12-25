package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.hud.games.GridRunnersCourse.Lane;
import com.github.NGoedix.videoplayer.hud.games.GridRunnersCourse.Stage;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.moments.Moments;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Random;

/** Grid Runners: the course as a floor plan with every team on it. The drawing is {@link GridRunnersMap}. */
public final class GridRunnersHud extends GameHud {

    /** Half the hotbar with the attack indicator next to it. */

    private final GridRunnersDemo demo = new GridRunnersDemo();

    public GridRunnersHud() {
        super("gr");
    }

    @Override
    public List<HudPiece> pieces() {
        CrownState.listen(new Results());
        scene("start", "before the launch", 0f);
        scene("room", "racing a time", GridRunnersDemo.IN_ROOM);
        scene("door", "gathering at the entrances", GridRunnersDemo.AT_DOOR);
        scene("end", "after the race", GridRunnersDemo.AFTER);
        return List.of(new Course());
    }

    private void scene(String id, String title, float raceSeconds) {
        Scenes.add("hud.gr." + id, "Grid Runners HUD, " + title, () -> {
            demo.startAt(raceSeconds);
            Demo.start(game);
        });
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        demo.fill(g, teams, random, t);
    }

    private final class Course extends Piece {
        private final GridRunnersMap map = new GridRunnersMap();

        Course() {
            super("course", "Course plan");
        }

        @Override
        public int width() {
            return GridRunnersMap.WIDTH;
        }

        @Override
        public int height() {
            return map.height();
        }

        /** On small screens the hotbar reaches under the plan, which then sits above the hearts. */
        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        @Override
        public boolean wanted() {
            return super.wanted() && !data().all().strings("r").isEmpty();
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            CrownState.Player subject = CrownState.player(Spectate.subject());
            CrownState.Player me = subject != null ? subject : CrownState.me();
            map.render(g, data(), me == null ? "" : me.team(), alpha, now);
        }
    }

    /** Hands your own finished times to the records and announces the first team home. */
    private final class Results implements CrownState.Listener {
        @Override
        public void onGame(GameData was, GameData now) {
            if (Demo.active() || !game.equals(was.id()) || !game.equals(now.id())) return;
            GridRunnersCourse before = new GridRunnersCourse(was, CrownState.teams());
            GridRunnersCourse after = new GridRunnersCourse(now, CrownState.teams());
            records(before, after);
            if (before.finished() > 0 || after.finished() == 0 || CrownState.hideScores()) return;
            Lane first = after.lanes.getFirst();
            Moments.show("round_win", first.team().name() + " are first home", "The course in " + Type.split(first.totalMs()), first.team());
        }

        private void records(GridRunnersCourse before, GridRunnersCourse after) {
            CrownState.Team mine = CrownState.myTeam();
            Lane old = mine == null ? null : before.lane(mine.id()), lane = mine == null ? null : after.lane(mine.id());
            if (old == null || lane == null) return;
            for (int i = old.splits().length; i < lane.splits().length; i++) {
                if (lane.split(i) >= 0) PersonalBests.report(game, "room", "Fastest room", lane.split(i), true);
            }
            if (old.stage() != Stage.DONE && lane.stage() == Stage.DONE && lane.totalMs() >= 0) {
                PersonalBests.report(game, "course", "Fastest course", lane.totalMs(), true);
            }
        }
    }
}
