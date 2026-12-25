package com.github.NGoedix.videoplayer.update;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.client.CrownServer;
import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.hud.Notices;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Says so when a newer CrownCore is out: a sign on the title screen ({@link UpdateSign}) and one short note in game.
 * Modrinth is asked once per start ({@link ReleaseCheck}), and never while the player has "Tell me about updates" off.
 * When Modrinth has no answer, the version a Crown server asks for in its ping ({@link CrownUpdateGate}) does instead.
 */
public final class UpdateNotice {

    /** Always our own page, never an address some server sent. */
    private static final String PAGE = "https://modrinth.com/mod/crown-core";

    /** Crown pages that carry an {@link UpdateTag}; they are private to their packages, hence by name. */
    private static final Set<String> TAGGED = Set.of("CrownPauseScreen", "SettingsScreen");

    private static boolean asked;
    private static boolean modrinthAnswered;
    private static String newest;
    /** The version the player said "Not now" to; an even newer one may speak up again. */
    private static String quietFor = "";
    private static boolean toldInGame;
    /** Set while a demo scene runs: nothing is remembered from it. */
    private static boolean demo;

    private UpdateNotice() {}

    public static void register() {
        quietFor = readQuiet();
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> ask());
        CrownConfig.updateNotice.onChange(on -> {
            if (on && Minecraft.getInstance() != null) ask();
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!toldInGame && mc.player != null) tellInGame();
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!available()) return;
            List<AbstractWidget> widgets = Screens.getButtons(screen);
            if (screen instanceof TitleScreen) widgets.add(new UpdateSign(screen, w));
            else if (screen instanceof CrownScreen && TAGGED.contains(screen.getClass().getSimpleName())) widgets.add(new UpdateTag(screen, widgets));
        });
        Scenes.add("update", "Update sign on the title screen", () -> {
            UpdateSign.replay();
            Minecraft.getInstance().setScreen(new Preview());
        });
        Scenes.add("update.tag", "Update tag on the settings page", () -> {
            demo = true;
            Pages.open("settings");
            demo = false;
        });
        Scenes.add("update.note", "Update note in game", () -> {
            demo = true;
            note();
            demo = false;
        });
    }

    /** A newer version is known and the player has not waved it off. */
    public static boolean available() {
        return demo || CrownConfig.updateNotice.get() && newest != null && !newest.equals(quietFor);
    }

    /** "CrownCore 2.1 is out"; without the number while streamer mode hides it. */
    public static String headline() {
        return StreamerMode.server() ? "A new CrownCore is out" : "CrownCore " + (demo ? "2.1" : newest) + " is out";
    }

    /** The same news as something to press. */
    static String invitation() {
        return StreamerMode.server() ? "Get the new CrownCore" : "Get CrownCore " + (demo ? "2.1" : newest);
    }

    static String detail() {
        return StreamerMode.server() ? "Yours still works" : "You have " + (demo ? "2.0" : CrownUpdateGate.ownVersion());
    }

    /** The version a server's ping asks for. Called every frame the server list is open, so it has to be cheap. */
    static void askedForByServer(String version) {
        if (modrinthAnswered || version.equals(newest) || !CrownConfig.updateNotice.get() || !ReleaseCheck.readable(version)) return;
        offer(version);
    }

    /** Quiet from now on, until something newer than this comes out. */
    static void notNow() {
        if (demo) return;
        quietFor = newest;
        writeQuiet();
    }

    /** Opens the project page behind the game's own "open this link?" question. */
    public static void openPage(Screen from) {
        Minecraft mc = Minecraft.getInstance();
        if (!StreamerMode.server()) {
            ConfirmLinkScreen.confirmLinkNow(from, PAGE, true);
            return;
        }
        mc.setScreen(new ConfirmLinkScreen(yes -> {
            if (yes) Util.getPlatform().openUri(PAGE);
            mc.setScreen(from);
        }, Component.literal("Open the CrownCore page?"), Component.literal("It opens in your browser."), PAGE,
                CommonComponents.GUI_CANCEL, true));
    }

    private static void ask() {
        if (asked || !CrownConfig.updateNotice.get()) return;
        asked = true;
        ReleaseCheck.start(SharedConstants.getCurrentVersion().name(), version -> Minecraft.getInstance().execute(() -> {
            modrinthAnswered = true;
            newest = null;
            offer(version);
        }));
    }

    private static void offer(String version) {
        String own = CrownUpdateGate.ownVersion();
        // a build that does not know its own version cannot say it is old
        if (!ReleaseCheck.readable(own) || CrownUpdateGate.compareVersions(own, version) >= 0) return;
        if (newest != null && CrownUpdateGate.compareVersions(newest, version) >= 0) return;
        newest = version;
        if (!available()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TitleScreen title && !hasSign(title)) Screens.getButtons(title).add(new UpdateSign(title, title.width));
    }

    private static boolean hasSign(Screen screen) {
        for (AbstractWidget widget : Screens.getButtons(screen)) if (widget instanceof UpdateSign) return true;
        return false;
    }

    /** Only on a Crown server: anywhere else the mod keeps to itself. */
    private static void tellInGame() {
        if (!CrownServer.isPresent() || demo || !available()) return;
        toldInGame = true;
        note();
    }

    private static void note() {
        Notices.push("crown", headline(), detail() + ". Get it from the title screen.");
    }

    // ---- "Not now", remembered in config/crown-update.txt ----

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("crown-update.txt");
    }

    private static String readQuiet() {
        try {
            return Files.exists(file()) ? Files.readString(file()).strip() : "";
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not read crown-update.txt: " + e);
            return "";
        }
    }

    private static void writeQuiet() {
        try {
            Files.writeString(file(), quietFor);
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not write crown-update.txt: " + e);
        }
    }

    /** The title screen as a picture on Crown's blue: only the sign can be clicked, and Esc goes back to the world. */
    private static final class Preview extends TitleScreen {
        @Override
        protected void init() {
            super.init();
            for (var child : children()) if (child instanceof AbstractWidget widget) widget.active = false;
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            CrownScreen.page(g, width, height, 1f);
            super.render(g, mouseX, mouseY, delta);
        }

        @Override
        public boolean shouldCloseOnEsc() {
            return true;
        }

        @Override
        public void added() {
            demo = true;
            super.added();
        }

        /** However it goes away, being kicked from the server included. */
        @Override
        public void removed() {
            demo = false;
            super.removed();
        }
    }
}
