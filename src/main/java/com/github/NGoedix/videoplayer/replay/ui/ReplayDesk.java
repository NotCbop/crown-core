package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Actor;
import com.github.NGoedix.videoplayer.replay.play.Camera;
import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * The controls over a running replay: the game's timeline with everybody sitting on its edge, transport, camera. It is
 * open as long as the replay is, so the cursor is always there; dragging with the right button looks around instead.
 */
final class ReplayDesk extends Screen {

    private static final long HIDE_AFTER = 3000, SAY = 1500, SAY_IN = 160, LEAVE_AGAIN = 2200;
    private static final int PANEL = 51;
    private static final float[] SPEEDS = {0.1f, 0.25f, 0.5f, 1f, 2f, 4f, 8f};

    final ReplayPlayer player;
    private final Story story;
    private final Spots spots = new Spots();
    private final Timeline timeline;
    private final Stands stands;
    private final PathPanel path;
    private final KeyHelp help;

    private final Motion.Glide shown = new Motion.Glide(380f, 0f), named = new Motion.Glide(260f, 0f);
    private final Set<KeyMapping> held = new HashSet<>();
    private boolean flyDown, flyUp;
    private boolean looking, hidden, cursorHidden, hudWasHidden;
    private long touched = Motion.now(), saidAt = -10_000, escapedAt = -10_000;
    private String said = "";
    private Actor caption;
    private int panelY;

    ReplayDesk(ReplayPlayer player) {
        super(Component.literal("Replay"));
        this.player = player;
        story = new Story(player.replay());
        timeline = new Timeline(player, story);
        stands = new Stands(player, story, spots);
        path = new PathPanel(player, story, spots);
        help = new KeyHelp(spots);
    }

    @Override
    public void added() {
        hudWasHidden = minecraft.options.hideGui;
        touched = Motion.now();
    }

    @Override
    public void removed() {
        timeline.release();
        look(false);
        cursor(false);
        minecraft.options.hideGui = hudWasHidden;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // The replay behind the controls is what is being looked at.
    }

    @Override
    public void tick() {
        if (ReplayPlayer.get() != player) {
            if (minecraft.screen == this) minecraft.setScreen(null);
            return;
        }
        if (!minecraft.isWindowActive()) {
            held.clear();
            flyDown = flyUp = false;
            if (looking) look(false);
        }
    }

    // ---- drawing ----

    /** While playing the controls make room after a while; any movement brings them back. */
    private boolean resting() {
        return player.playing() && !help.wanted && !timeline.dragging() && Motion.now() - touched > HIDE_AFTER;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        Draw.resetClips();
        if (ReplayPlayer.get() != player) return;
        steer();
        boolean resting = resting() || hidden;
        cursor(resting && !looking);
        float a = shown.to(resting ? 0f : 1f);
        if (hidden && a < 0.5f) return;
        int margin = width < 360 ? 2 : 6, w = width - 2 * margin, stand = stands.layout(w - 24, height);
        panelY = height - PANEL - 4;
        int top = panelY - stand + 1;
        spots.begin(mouseX, mouseY, !looking && !timeline.dragging());
        caption(g, margin, Math.round(Motion.lerp(height - 28, top - 34, a)), hidden ? a : 1f);
        if (a > 0.01f) {
            g.pose().pushMatrix();
            g.pose().translate(0f, Motion.reduced() ? 0f : (1f - a) * (PANEL + stand + 8));
            stands.draw(g, margin + 12, top, w - 24, a);
            Kit.panel(g, margin, panelY, w, PANEL, Ink.ROYAL, a, 4, Kit.TOP, true);
            timeline.draw(g, margin + 11, panelY + 4, w - 22, a);
            deck(g, margin, panelY + 32, w, a);
            g.pose().popMatrix();
            header(g, a * (1f - help.covering()));
            path.draw(g, width - margin, HEADER, top - 16, a);
            help.draw(g, width, top - 12, a);
        }
        say(g, top);
        if (a > 0.95f && !looking) tips(g, mouseX, mouseY, top);
    }

    private void tips(GuiGraphics g, int mouseX, int mouseY, int top) {
        if (!help.wanted) timeline.tip(g, mouseX, mouseY, width, panelY - 1);
        stands.tip(g, top - 1, width, mouseX);
        spots.tip(g, width);
    }

    /** Time on the left, the transport in the middle, speed and camera on the right. */
    private void deck(GuiGraphics g, int x, int y, int w, float a) {
        int right = x + w - 8, left = x + 11;
        String time = Words.time(player.seconds());
        Type.gold(g, time, left, y, 2, a, Type.LEFT);
        left += Type.width(Type.title(time)) * 2 + 5;
        if (w >= 400) {
            Component of = Type.body("of " + Words.time(player.length()));
            Type.on(g, of, left, y + 6, Ink.a(a, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
            left += Type.width(of) + 4;
        }
        int camera = right - 92;
        camera(g, camera, y, a);
        int speeds = w >= 560 ? camera - 68 : w >= 400 ? camera - 30 : camera;
        if (w >= 560) stairs(g, speeds, y, a);
        else if (w >= 400) spots.word(g, "speed", speeds, y, 28, Words.speed(player.speed()), a, "Speed, click for the next one", this::nextSpeed);
        transport(g, left, speeds, x + w / 2, y, w, a);
    }

    private void transport(GuiGraphics g, int from, int to, int middle, int y, int w, float a) {
        boolean tens = w >= 560, steps = w >= 340;
        int side = 18 + (tens ? 24 : 0) + 20 + (steps ? 18 : 0) - 2, play = 38;
        int cx = Math.max(from + side + play / 2, Math.min(to - 4 - side - play / 2, middle));
        int x = cx - play / 2 - side;
        spots.icon(g, "prev", x, y, 20, "arrow_left", false, a, "Previous event", () -> go(story.previous(player.tick())));
        x += 18;
        if (tens) {
            spots.word(g, "back10", x, y, 26, "-10", a, null, () -> skip(-10));
            x += 24;
        }
        spots.word(g, "back5", x, y, 22, "-5", a, null, () -> skip(-5));
        x += 20;
        if (steps) {
            spots.word(g, "step_back", x, y, 20, "<", a, "One tick back", () -> player.step(-1));
            x += 18;
        }
        play(g, x, y - 2, play, a);
        x += play - 2;
        if (steps) {
            spots.word(g, "step", x, y, 20, ">", a, "One tick on", () -> player.step(1));
            x += 18;
        }
        spots.word(g, "on5", x, y, 22, "+5", a, null, () -> skip(5));
        x += 20;
        if (tens) {
            spots.word(g, "on10", x, y, 26, "+10", a, null, () -> skip(10));
            x += 24;
        }
        spots.icon(g, "next", x, y, 20, "arrow_right", false, a, "Next event", () -> go(story.next(player.tick())));
    }

    private void play(GuiGraphics g, int x, int y, int w, float a) {
        int push = spots.down("play") ? 1 : 0;
        Pieces.slab(g, x, y + push, w, 20, 5, Ink.mix(Ink.GOLD, Ink.GOLD_LIGHT, spots.hover("play") * 0.6f), Ink.GOLD_OUTLINE, a);
        if (player.playing()) {
            int bar = Ink.a(a, Ink.GOLD_OUTLINE);
            g.fill(x + w / 2 - 5, y + 5 + push, x + w / 2 - 1, y + 15 + push, bar);
            g.fill(x + w / 2 + 2, y + 5 + push, x + w / 2 + 6, y + 15 + push, bar);
        } else {
            Icon.large(g, "play", x + (w - 16) / 2f, y + 2 + push, a);
        }
        spots.add("play", x + 2, y, w - 4, 20, null, this::toggle);
    }

    /** Seven steps from a tenth to eight times; the ones up to the current speed are lit. */
    private void stairs(GuiGraphics g, int x, int y, float a) {
        for (int i = 0; i < SPEEDS.length; i++) {
            float speed = SPEEDS[i];
            String id = "speed" + i;
            int h = 4 + i * 2, sx = x + i * 5, top = y + KEY_BASE - h;
            boolean lit = player.speed() >= speed - 0.001f;
            int rgb = lit ? (speed == 1f ? Ink.GOLD_LIGHT : Ink.GOLD) : Ink.dark(Ink.ROYAL, 0.45f - spots.hover(id) * 0.3f);
            g.fill(sx, top, sx + 4, y + KEY_BASE, Ink.a(a, rgb));
            if (lit) g.fill(sx, y + KEY_BASE - 1, sx + 4, y + KEY_BASE, Ink.a(a, Ink.GOLD_UNDER));
            spots.add(id, sx, y - 1, 5, KEY_BASE + 2, Words.speed(speed), () -> speed(speed));
        }
        Type.on(g, Type.title(Words.speed(player.speed())), x + 38, y + 5, Ink.a(a, Ink.CREAM), Ink.ROYAL, Type.LEFT);
    }

    private static final int KEY_BASE = 16;
    /** Down to here the top of the window belongs to the map name and Leave. */
    private static final int HEADER = 34;

    private void camera(GuiGraphics g, int x, int y, float a) {
        Camera camera = player.camera();
        spots.icon(g, "free", x, y, 20, "freecam", camera.mode() == Camera.Mode.FREE, a, "Fly freely", this::free);
        spots.icon(g, "follow", x + 18, y, 20, "person", camera.mode() == Camera.Mode.FOLLOW, a, "Follow a player", this::follow);
        spots.icon(g, "pov", x + 36, y, 20, "eye", camera.mode() == Camera.Mode.POV, a, "Through their eyes", this::pov);
        spots.icon(g, "camera", x + 54, y, 20, "film", path.wanted, a, "Camera path", () -> path.wanted = !path.wanted);
        spots.icon(g, "help", x + 72, y, 20, "help", help.wanted, a, "All keys", () -> help.wanted = !help.wanted);
    }

    /** What is being watched, hanging from the top edge, and the way out. */
    private void header(GuiGraphics g, float a) {
        Games.Game game = Games.of(story.header.game);
        String title = story.header.shownTitle().isBlank() ? "Replay" : story.header.shownTitle();
        g.pose().pushMatrix();
        g.pose().translate(0f, Motion.reduced() ? 0f : (a - 1f) * 24f);
        int x = 8;
        String place = story.header.map.isBlank() ? Words.when(story.header.startedAt) : story.header.map;
        int plate = Type.width(Type.title(title)) + 18;
        boolean room = width - plate - Type.width(Type.body(place)) > 170;
        if (room) Kit.panel(g, x + 20 + plate - 6, -3, Type.width(Type.body(place)) + 20, 17, Ink.NIGHT, a, 4, Kit.BOTTOM, false);
        Pieces.checker(g, game, x, 0, 24, 19, 3, Kit.BL, 0f, a);
        if (game != null) game.drawIcon(g, x + 2, 1, 16, a);
        else Icon.large(g, "film", x + 2, 1, a);
        Kit.titlePlate(g, title, x + 20, 0, a, -1f);
        if (room) Type.on(g, Type.body(place), x + 20 + plate + 6, 3, Ink.a(a, Ink.CREAM), Ink.NIGHT, Type.LEFT);
        int w = Type.width(Type.title("Leave")) + 27, lx = width - 8 - w;
        Kit.panel(g, lx, -3, w, 21, Ink.mix(0xC23B3B, 0xE0564F, spots.hover("leave")), a, 4, Kit.BOTTOM, false);
        Icon.draw(g, "exit", lx + 7, 3.5f, a);
        Type.on(g, Type.title("Leave"), lx + 20, 4, Ink.a(a, Ink.CREAM), 0xC23B3B, Type.LEFT);
        spots.add("leave", lx, 0, w, 18, null, this::leave);
        g.pose().popMatrix();
    }

    /** Whom the camera is with, like a name strip on television. It stays when the controls make room. */
    private void caption(GuiGraphics g, int x, int y, float alpha) {
        int actor = player.camera().actor();
        if (actor >= 0) caption = story.header.actor(actor);
        float p = named.to(actor >= 0 ? 1f : 0f), a = p * alpha;
        if (caption == null || a <= 0.02f) return;
        int rgb = caption.rgb() & 0xFFFFFF;
        Component name = Type.title(StreamerMode.shown(caption.name()));
        int w = Math.max(98, Type.width(name) + 46);
        g.pose().pushMatrix();
        g.pose().translate(x + (Motion.reduced() ? 0f : (p - 1f) * 24f), y);
        Kit.strip(g, 0, 0, w, 22, rgb, a, 9);
        g.fill(0, 22, w - 9, 23, Ink.a(a, Ink.dark(rgb, 0.7f)));
        Kit.cut(g, 3, -3, 22, 24, 1, Kit.ALL, Ink.a(a, Ink.dark(rgb, 0.66f)), Ink.a(a, Ink.dark(rgb, 0.66f)));
        boolean in = story.in(caption.index(), player.tick());
        Heads.draw(g, caption.id(), caption.name(), 6, 0, 16, Ink.a(a, in ? Ink.WHITE : 0x56607C));
        Type.on(g, name, 30, 3, Ink.a(a, Ink.textOn(rgb)), rgb, Type.LEFT);
        if (in) {
            float health = player.health(caption.index());
            Kit.gauge(g, 30, 14, w - 46, 5, health / 20f, health > 8 ? Ink.GOOD : Ink.BAD, rgb, a);
        } else {
            Type.on(g, Type.body("Out"), 30, 12, Ink.a(a, Ink.textOn(rgb)), rgb, Type.LEFT);
        }
        g.pose().popMatrix();
    }

    /** A short answer to a key or the wheel, in the middle above the controls. */
    private void say(GuiGraphics g, int top) {
        float p = Motion.progress(Motion.now(), saidAt, 0, SAY_IN), out = Motion.progress(Motion.now(), saidAt, SAY, 260);
        float a = p * (1f - out);
        if (said.isEmpty() || a <= 0.02f || hidden) return;
        Component t = Type.title(said);
        int w = Type.width(t) + 20, y = Math.round(Motion.lerp(height - 26, top - 22, shown.get()));
        int x = (width - w) / 2;
        if (path.wanted) x = Math.max(4, Math.min(x, width - 16 - PathPanel.WIDTH - w));
        g.nextStratum();
        Kit.plate(g, x, y, w, 15, a, Kit.DIAGONAL, -1f);
        Kit.plateText(g, t, x + w / 2f, y + 3, a, Type.CENTER);
    }

    private void say(String text) {
        long now = Motion.now();
        // Still up: only the words change, it does not fade in again.
        saidAt = now - saidAt > SAY ? now : now - SAY_IN;
        said = text;
    }

    // ---- what the controls do ----

    private void toggle() {
        player.toggle();
        Sfx.ui("replay_play");
    }

    private void go(int tick) {
        player.seek(tick);
    }

    private void skip(int seconds) {
        player.seek(player.tick() + seconds * 20);
    }

    private void speed(float speed) {
        player.speed(speed);
        say(Words.speed(player.speed()) + " speed");
    }

    private void nextSpeed() {
        speed(player.speed() >= SPEEDS[SPEEDS.length - 1] ? SPEEDS[0] : neighbour(1));
    }

    private float neighbour(int by) {
        int at = 0;
        for (int i = 0; i < SPEEDS.length; i++) if (player.speed() >= SPEEDS[i] - 0.001f) at = i;
        return SPEEDS[Math.max(0, Math.min(SPEEDS.length - 1, at + by))];
    }

    private void free() {
        player.camera().free();
    }

    /** The player on screen, or the first who is still in. */
    private int somebody() {
        if (player.camera().actor() >= 0) return player.camera().actor();
        if (caption != null && story.in(caption.index(), player.tick())) return caption.index();
        for (Story.Side s : story.sides) for (Actor a : s.players()) if (player.alive(a.index())) return a.index();
        return -1;
    }

    private void follow() {
        player.camera().follow(somebody());
    }

    private void pov() {
        player.camera().pov(somebody());
    }

    private void addSpot() {
        player.camera().addKeyframe();
        path.wanted = true;
        say("Camera spot at " + Words.time(player.seconds()));
    }

    private void leave() {
        player.close();
        if (minecraft.screen == this) minecraft.setScreen(null);
    }

    // ---- looking and flying ----

    private void look(boolean on) {
        if (on == looking) return;
        looking = on;
        // Straight to GLFW: the game's own way of catching the mouse would close this screen.
        GLFW.glfwSetInputMode(minecraft.getWindow().handle(), GLFW.GLFW_CURSOR, on ? GLFW.GLFW_CURSOR_DISABLED : GLFW.GLFW_CURSOR_NORMAL);
        cursorHidden = false;
        if (!on) held.removeIf(k -> k == minecraft.options.keyJump || k == minecraft.options.keyShift);
    }

    private void cursor(boolean hide) {
        if (looking || hide == cursorHidden) return;
        cursorHidden = hide;
        GLFW.glfwSetInputMode(minecraft.getWindow().handle(), GLFW.GLFW_CURSOR, hide ? GLFW.GLFW_CURSOR_HIDDEN : GLFW.GLFW_CURSOR_NORMAL);
    }

    private double axis(KeyMapping plus, KeyMapping minus) {
        return (held.contains(plus) ? 1 : 0) - (held.contains(minus) ? 1 : 0);
    }

    private void steer() {
        Options o = minecraft.options;
        double up = axis(o.keyJump, o.keyShift) + (flyUp ? 1 : 0) - (flyDown ? 1 : 0);
        double forward = axis(o.keyUp, o.keyDown), side = axis(o.keyRight, o.keyLeft);
        if (forward == 0 && side == 0 && up == 0) return;
        if (player.camera().mode() != Camera.Mode.FREE) free();
        player.camera().drive(forward, side, Math.max(-1, Math.min(1, up)));
    }

    /** The same feel as looking around in the game (see MouseHandler#turnPlayer). */
    private void turn(double dx, double dy) {
        Window window = minecraft.getWindow();
        Options o = minecraft.options;
        double s = o.sensitivity().get() * 0.6 + 0.2, k = s * s * s * 8 * 0.15;
        double x = dx * window.getScreenWidth() / window.getGuiScaledWidth() * k, y = dy * window.getScreenHeight() / window.getGuiScaledHeight() * k;
        player.camera().look(o.invertMouseX().get() ? -x : x, o.invertMouseY().get() ? -y : y);
    }

    /** The player drawn nearest to a point of the screen, -1 when nobody is close. */
    private int actorAt(double mx, double my) {
        Vec3 eye = player.camera().position(), ahead = Vec3.directionFromRotation(player.camera().pitch(), player.camera().yaw());
        int best = -1;
        double near = Double.MAX_VALUE;
        for (Actor a : player.actors()) {
            Vec3 body = player.position(a.index()).add(0, 1, 0), off = body.subtract(eye);
            double distance = off.length();
            if (off.dot(ahead) <= 0.2 || distance < 0.5) continue;
            Vec3 p = minecraft.gameRenderer.projectPointToScreen(body);
            double dx = (p.x + 1) / 2 * width - mx, dy = (1 - p.y) / 2 * height - my;
            // Bigger on screen when close by; small ones still get a target one can hit.
            double reach = Math.max(9, height * 0.75 / distance);
            if (Math.abs(dx) < reach * 0.6 && Math.abs(dy) < reach && distance < near) {
                near = distance;
                best = a.index();
            }
        }
        return best;
    }

    // ---- input ----

    @Override
    public void mouseMoved(double x, double y) {
        touched = Motion.now();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        touched = Motion.now();
        if (looking || timeline.dragging()) return true;
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            look(true);
            return true;
        }
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT || hidden || shown.get() < 0.5f) return true;
        if (spots.click(event.x(), event.y(), doubleClick) || timeline.press(event.x(), event.y())) return true;
        if (event.y() >= panelY) return true;
        int actor = actorAt(event.x(), event.y());
        if (actor >= 0) {
            Sfx.ui("ui_click");
            if (doubleClick) player.camera().pov(actor);
            else player.camera().follow(actor);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        touched = Motion.now();
        if (looking) turn(dx, dy);
        else timeline.drag(event.x());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) look(false);
        else if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) timeline.release();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (!hidden) touched = Motion.now();
        if (!looking && !hidden && my >= panelY) return timeline.wheel(mx, my, scrollY);
        Camera camera = player.camera();
        camera.scroll(scrollY);
        if (camera.mode() == Camera.Mode.FREE) say(blocks(camera.flySpeed()) + " a second");
        else if (camera.mode() == Camera.Mode.FOLLOW) say(blocks(camera.distance()) + " away");
        return true;
    }

    private static String blocks(double n) {
        return n < 10 ? String.format(Locale.ROOT, "%.1f blocks", n) : Math.round(n) + " blocks";
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        Options o = minecraft.options;
        if (event.isEscape()) {
            escape();
            return true;
        }
        if (o.keyToggleGui.matches(event)) {
            hidden = !hidden;
            minecraft.options.hideGui = hidden || hudWasHidden;
            touched = Motion.now();
            return true;
        }
        if (!event.hasControlDown() && flies(event, true)) return true;
        if (!hidden) touched = Motion.now();
        return command(event) || super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        return flies(event, false) || super.keyReleased(event);
    }

    /** Movement keys always fly; jump and sneak only while looking around, because space also plays and pauses. */
    private boolean flies(KeyEvent event, boolean down) {
        Options o = minecraft.options;
        for (KeyMapping key : new KeyMapping[]{o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift}) {
            boolean upright = key == o.keyJump || key == o.keyShift;
            if (!key.matches(event) || upright && down && !looking) continue;
            if (down) held.add(key);
            else held.remove(key);
            return down || !upright;
        }
        if (event.key() == GLFW.GLFW_KEY_E) flyUp = down;
        else if (event.key() == GLFW.GLFW_KEY_Q) flyDown = down;
        else return false;
        return true;
    }

    private boolean command(KeyEvent event) {
        switch (event.key()) {
            case GLFW.GLFW_KEY_SPACE -> toggle();
            case GLFW.GLFW_KEY_LEFT -> skip(event.hasShiftDown() ? -10 : -5);
            case GLFW.GLFW_KEY_RIGHT -> skip(event.hasShiftDown() ? 10 : 5);
            case GLFW.GLFW_KEY_J -> skip(-10);
            case GLFW.GLFW_KEY_L -> skip(10);
            case GLFW.GLFW_KEY_COMMA -> player.step(-1);
            case GLFW.GLFW_KEY_PERIOD -> player.step(1);
            case GLFW.GLFW_KEY_UP -> go(story.next(player.tick()));
            case GLFW.GLFW_KEY_DOWN -> go(story.previous(player.tick()));
            case GLFW.GLFW_KEY_HOME -> go(0);
            case GLFW.GLFW_KEY_END -> go(story.header.ticks - 1);
            case GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> speed(neighbour(-1));
            case GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> speed(neighbour(1));
            case GLFW.GLFW_KEY_TAB -> {
                if (event.hasShiftDown()) player.camera().previous();
                else player.camera().next();
            }
            case GLFW.GLFW_KEY_1 -> free();
            case GLFW.GLFW_KEY_2 -> follow();
            case GLFW.GLFW_KEY_3 -> pov();
            case GLFW.GLFW_KEY_K -> addSpot();
            case GLFW.GLFW_KEY_P -> {
                if (player.camera().path().size() > 1) player.camera().playPath();
                else say("Add two camera spots first");
            }
            case GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_SLASH -> help.wanted = !help.wanted;
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Closes what is open first. Leaving takes two presses, a replay is too easily lost otherwise. */
    private void escape() {
        touched = Motion.now();
        if (hidden) {
            hidden = false;
            minecraft.options.hideGui = hudWasHidden;
        } else if (help.wanted) {
            help.wanted = false;
        } else if (path.wanted) {
            path.wanted = false;
        } else if (Motion.now() - escapedAt < LEAVE_AGAIN) {
            leave();
        } else {
            escapedAt = Motion.now();
            say("Press Esc again to leave");
        }
    }

    @Override
    public void onClose() {
        leave();
    }
}
