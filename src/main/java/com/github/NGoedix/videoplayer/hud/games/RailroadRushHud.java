package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.FontDescription;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Railroad Rush: the ten railways side by side, seen from above and true to scale. While building, every team's head
 * waits at the last gate it opened and your TNT carts roll towards the next one; a red cross stays where the last one
 * broke down, which is where the track needs work. In the end the golden carts race along the same lines. A gold rush
 * swaps the map for the mine with your crew on its piles of gold.
 */
public final class RailroadRushHud extends GameHud {

    /** The dark ground everything lies on. */
    static final int EARTH = 0x5A3008;
    private static final int START = 1, BUILD = 2, RUSH = 3, RUN = 4, RESULT = 5;

    private final RailroadRushDemo demo = new RailroadRushDemo();

    public RailroadRushHud() {
        super("rrr");
    }

    @Override
    public List<HudPiece> pieces() {
        CrownState.listen(new Records());
        scene("rush", "gold rush", RailroadRushDemo.RUSH_AT);
        scene("run", "golden carts", RailroadRushDemo.RUN_AT);
        scene("end", "result", RailroadRushDemo.RESULT_AT);
        return List.of(new Railway());
    }

    private void scene(String id, String title, float from) {
        Scenes.add("hud.rrr." + id, "Railroad Rush " + title, () -> {
            demo.startAt(from);
            Demo.start(game);
        });
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        demo.fill(g, teams, players, random, t);
    }

    private static int stage(GameData data) {
        return data.all().i("s", START);
    }

    /** Hands in your own final numbers, once, when the server settles them. */
    private final class Records implements CrownState.Listener {
        @Override
        public void onGame(GameData was, GameData now) {
            if (!game.equals(was.id()) || !game.equals(now.id()) || Demo.active()) return;
            int mined = OwnTeam.data(game).me().i("m", 0);
            if (mined > 0 && stage(was) == RUSH && stage(now) != RUSH) {
                PersonalBests.report(game, "rush", "Most gold in one rush", mined, false);
            }
            CrownState.Team mine = CrownState.myTeam();
            if (mine == null || stage(was) == RESULT || stage(now) != RESULT) return;
            // Not when the cart stops: the distance of that message may still be the one before.
            int ran = now.team(mine.id()).i("d", 0);
            if (ran > 0) PersonalBests.report(game, "run", "Longest golden cart run", ran, false);
        }
    }

    private final class Railway extends Piece {
        private static final int W = 170, H = 95;
        private static final int TOP = 5, FIELD_Y = 17, FIELD_H = 65;
        private static final int LINE_X = 13, LINE_W = 145;
        /** Your lane, and the room around it that keeps your head and carts off the neighbours. */
        private static final int OWN_H = 13, OWN_GAP = 2;
        private static final int WORDS_W = W - 14;

        private final Map<String, RailroadRushLine> lines = new HashMap<>();
        private final RailroadRushMine mine = new RailroadRushMine();
        private final RailroadRushCarts carts = new RailroadRushCarts();
        private final TeamSecrets secrets = new TeamSecrets() {
            @Override
            protected void team(CrownState.Team team, GameData sent, JsonObject keys) {
                if (stage(sent) == BUILD) carts.read(team.number(), sent.team(team.id()).i("l", 0), keys);
                else carts.clear();
            }
        };
        private final Motion.Glide inMine = new Motion.Glide(700f);
        private final Motion.Glide number = new Motion.Glide(500f, 0f);
        private final Motion.Glide numberShown = new Motion.Glide(300f, 0f);
        private boolean metres;
        private String plate = "";
        private long plateAt;

        Railway() {
            super("line", "Railway");
            CrownState.listen(new CrownState.Listener() {
                @Override
                public void onEvent(CrownState.Event was, CrownState.Event now) {
                    if (!was.game().equals(now.game())) forget();
                }

                @Override
                public void onClear() {
                    forget();
                }
            });
        }

        /** The next match starts with fresh lines instead of rolling everything back. */
        private void forget() {
            lines.clear();
            carts.clear();
            mine.clear();
            plate = "";
        }

        @Override
        public int width() {
            return W;
        }

        @Override
        public int height() {
            return H;
        }

        /** In a narrow window the hotbar reaches under the piece: then it sits above the hunger bar instead. */
        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            CrownState.Player subject = Spectate.watching() == null ? CrownState.me() : CrownState.player(Spectate.watching());
            CrownState.Team own = subject == null ? CrownState.myTeam() : subject.teamInfo();
            GameData data = secrets.with(data(), own);
            int stage = stage(data);
            GameData.Bag line = data.team(own == null ? "" : own.id());

            int rgb = Ink.dark(Games.of(game).rgb(), 0.30f);
            Kit.panel(g, 0, TOP, W, H - TOP - 1, rgb, alpha);
            field(g, alpha);
            float mineP = inMine.to(stage == RUSH && crewKnown(own) ? 1f : 0f);
            boolean moving = mineP > 0.001f && mineP < 0.999f;
            if (moving) Draw.clip(g, 3, FIELD_Y, W - 6, FIELD_H);
            if (mineP < 0.999f) {
                g.pose().pushMatrix();
                g.pose().translate(-mineP * W, 0f);
                railways(g, data, own, stage, alpha, now);
                g.pose().popMatrix();
            }
            if (mineP > 0.001f && own != null) {
                g.pose().pushMatrix();
                g.pose().translate((1f - mineP) * W, 0f);
                mine.draw(g, own, own.players(), data, 5, FIELD_Y, W - 10, FIELD_H, alpha);
                g.pose().popMatrix();
            } else if (mineP <= 0.001f) {
                mine.clear();
            }
            if (moving) Draw.unclip(g);
            title(g, stage, data.all().i("n", 0), alpha, now);
            bigNumber(g, data, own, line, stage, alpha, now);
            Type.on(g, Type.fit(sentence(data, subject, own, line, stage), FontDescription.DEFAULT, WORDS_W),
                    7, H - 11, Ink.a(alpha, Ink.quietOn(rgb)), rgb, Type.LEFT);
        }

        /** The game's own checker as the desert floor, dark enough for ten bright railways. */
        private void field(GuiGraphics g, float alpha) {
            Games.of(game).drawChecker(g, 3, FIELD_Y, W - 6, FIELD_H, 0f, alpha);
            int shade = Ink.a(alpha * 0.62f, 0x2A1402);
            g.fill(3, FIELD_Y, W - 3, FIELD_Y + FIELD_H, shade);
            g.fill(3, FIELD_Y, W - 3, FIELD_Y + 1, Ink.a(alpha * 0.6f, 0x1C0D02));
        }

        private void railways(GuiGraphics g, GameData data, CrownState.Team own, int stage, float alpha, long now) {
            List<CrownState.Team> order = order(data, stage);
            if (order.isEmpty()) return;
            boolean mineIsHere = own != null && order.stream().anyMatch(t -> t.id().equals(own.id()));
            int others = order.size() - (mineIsHere ? 1 : 0);
            int ownH = mineIsHere ? OWN_H + 2 * OWN_GAP : 0;
            int pitch = others == 0 ? 0 : Math.min(8, (FIELD_H - 1 - ownH) / others);
            int y = FIELD_Y + 1 + (FIELD_H - 1 - ownH - others * pitch) / 2;
            int ownY = -1;
            for (CrownState.Team t : order) {
                boolean isOwn = mineIsHere && t.id().equals(own.id());
                int h = isOwn ? ownH : pitch;
                if (isOwn) {
                    ownY = y + OWN_GAP;
                } else {
                    line(t).draw(g, t, data.team(t.id()), LINE_X, y, LINE_W, h, false, stage >= RUN, alpha, now);
                }
                y += h;
            }
            // Last, because its head and carts reach over the neighbours.
            if (ownY >= 0) line(own).draw(g, own, data.team(own.id()), LINE_X, ownY, LINE_W, OWN_H, true, stage >= RUN, alpha, now);
        }

        private RailroadRushLine line(CrownState.Team t) {
            return lines.computeIfAbsent(t.id(), k -> new RailroadRushLine());
        }

        /** Side by side as in the arena; once the result is in, the longest run on top. */
        private List<CrownState.Team> order(GameData data, int stage) {
            List<CrownState.Team> out = new ArrayList<>(CrownState.teams());
            out.sort(Comparator.comparingInt(CrownState.Team::number));
            if (stage == RESULT && !CrownState.hideScores()) {
                out.sort(Comparator.comparingInt(t -> data.team(t.id()).i("r", 99)));
            }
            return out;
        }

        private void title(GuiGraphics g, int stage, int rushes, float alpha, long now) {
            String s = switch (stage) {
                case BUILD -> rushes >= 3 ? "Last repairs" : "Lay the track";
                case RUSH -> "Gold rush " + rushes + " of 3";
                case RUN -> "Golden cart run";
                case RESULT -> "Final distances";
                default -> "Railroad Rush";
            };
            if (!s.equals(plate)) {
                plate = s;
                plateAt = now;
            }
            Kit.titlePlate(g, s, 6, 0, alpha, Motion.reduced() ? -1f : (now - plateAt) / 700f);
        }

        /** Metres of the cart that matters now, or the crew's gold. */
        private void bigNumber(GuiGraphics g, GameData data, CrownState.Team own, GameData.Bag line, int stage, float alpha, long now) {
            int value = -1;
            if (own != null) {
                if (stage == RUSH) value = crewKnown(own) ? crewGold(data, own) : -1;
                else if (stage >= RUN && line.has("d")) value = Math.round(line(own).gold(now));
                else if (stage == BUILD) value = toGate(line);
            }
            float shown = numberShown.to(value < 0 ? 0f : 1f);
            if (value >= 0) {
                if (metres != (stage != RUSH) || shown < 0.05f) number.snap(value);
                metres = stage != RUSH;
                number.to(value);
            }
            int right = W - 6;
            String unit = metres ? "m" : "gold";
            Type.gold(g, unit, right, 7, 1, alpha * shown, Type.RIGHT);
            right -= Type.width(Type.title(unit)) + 2;
            Type.gold(g, Type.number(Math.round(number.get())), right, 0, 2, alpha * shown, Type.RIGHT);
        }

        /** The gold is told to the crew only: whoever watches keeps looking at the railways during a rush. */
        private static boolean crewKnown(CrownState.Team team) {
            if (team == null || Demo.active()) return team != null;
            for (CrownState.Player p : team.players()) if (CrownState.vital(p.id()) != null) return true;
            return false;
        }

        private static int crewGold(GameData data, CrownState.Team team) {
            int sum = 0;
            for (CrownState.Player p : team.players()) sum += data.player(p.id()).i("m", 0);
            return sum;
        }

        /** Metres between the foremost TNT cart and the gate it has to hit, -1 while none is rolling. */
        private static int toGate(GameData.Bag line) {
            GameData.Bag carts = line.bag("c");
            int front = -1;
            for (String id : carts.json().keySet()) front = Math.max(front, carts.i(id, 0));
            return front < 0 ? -1 : Math.max(0, RailroadRushLine.goal(line.i("l", 0)) - front);
        }

        /** The one line of words under the picture. */
        private String sentence(GameData data, CrownState.Player subject, CrownState.Team own, GameData.Bag line, int stage) {
            int gates = line.i("l", 0);
            String cart = own != null && own.equals(CrownState.myTeam()) ? "Your" : "Their";
            return switch (stage) {
                case BUILD -> {
                    if (own == null) yield "TNT carts open the gates";
                    if (toGate(line) >= 0) yield cart + " TNT cart to " + (gates < 5 ? "gate " + (gates + 1) : "the end");
                    if (!line.has("x")) yield gates < 5 ? "Gate " + (gates + 1) + " of 5 is next" : "On to the end of the line";
                    int left = Math.max(1, RailroadRushLine.goal(gates) - line.i("x", 0));
                    yield "Last cart fell " + left + " m short";
                }
                case RUSH -> !crewKnown(own) ? "Every crew is in the mine" : miners(data, subject, own);
                case RUN -> run(own, line);
                case RESULT -> result(data, own, line);
                default -> {
                    long best = PersonalBests.best(game, "run");
                    yield best > 0 ? "Your longest run is " + Type.number(best) + " m" : "Five gates on the line";
                }
            };
        }

        private String miners(GameData data, CrownState.Player subject, CrownState.Team own) {
            CrownState.Player top = null;
            int most = 0;
            for (CrownState.Player p : own.players()) {
                int m = data.player(p.id()).i("m", 0);
                if (m > most) {
                    most = m;
                    top = p;
                }
            }
            if (top == null) return "Dig down, then glide";
            long best = PersonalBests.best(game, "rush");
            int yours = subject == null || !subject.isMe() ? 0 : data.player(subject.id()).i("m", 0);
            if (best > 0 && yours > best) return "Your best rush yet";
            if (best > 0 && yours > 0 && best - yours < 10) return (best - yours + 1) + " more for your best rush";
            return top.isMe() ? "You have mined the most" : named(top.shownName(), " has mined the most");
        }

        private String run(CrownState.Team own, GameData.Bag line) {
            if (CrownState.hideScores() && !line.has("d")) return "The distances are secret";
            if (own == null || !line.has("d")) return "All carts are rolling";
            boolean yours = own.equals(CrownState.myTeam());
            if (line.b("f", false)) return yours ? "Your cart has stopped" : "Their cart has stopped";
            long best = PersonalBests.best(game, "run");
            if (yours && best > 0) return line.i("d", 0) > best ? "Your longest run yet" : "Your longest run is " + Type.number(best) + " m";
            return "Two coins for every metre";
        }

        private String result(GameData data, CrownState.Team own, GameData.Bag line) {
            if (CrownState.hideScores()) return "All carts have stopped";
            int place = line.i("r", 0);
            CrownState.Team first = null, second = null;
            for (CrownState.Team t : CrownState.teams()) {
                int r = data.team(t.id()).i("r", 0);
                if (r == 1 && first == null) first = t;
                else if (r == 1 || r == 2) second = t;
            }
            if (first == null) return "All carts have stopped";
            if (own == null || place == 0) return named(first.name(), " won the run");
            int gap = Math.abs(data.team((place == 1 && second != null ? second : first).id()).i("d", 0) - line.i("d", 0));
            String who = own.equals(CrownState.myTeam()) ? "You" : "They";
            if (place == 1) return who + " won by " + (gap == 0 ? "the faster time" : gap + " m");
            return Type.ordinal(place) + (gap == 0 ? ", beaten only on time" : ", " + gap + " m behind first");
        }

        /** Shortens the name rather than the sentence when both do not fit. */
        private static String named(String name, String rest) {
            return Type.fit(name, FontDescription.DEFAULT, WORDS_W - Type.width(Type.body(rest))).getString() + rest;
        }
    }
}
