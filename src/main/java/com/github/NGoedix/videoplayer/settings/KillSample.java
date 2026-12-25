package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.killfeed.KillEntry;
import com.github.NGoedix.videoplayer.killfeed.KillFeed;
import com.github.NGoedix.videoplayer.killfeed.KillFeedRenderer;
import com.github.NGoedix.videoplayer.killfeed.KillMethod;
import com.github.NGoedix.videoplayer.killfeed.PlayerRef;
import com.github.NGoedix.videoplayer.state.Teams;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A pretend fight for the settings page, drawn by the real kill feed so that every option shows for what it is. */
final class KillSample {

    private static final long FILL_MS = 170, NEXT_MS = 2600;

    /** A made-up player: the usual one would ask Mojang for the skin of a stranger with that name. */
    private static final class Pretend extends PlayerRef {
        Pretend(String name, String team) {
            super(name, Teams.look(team).rgb());
        }

        @Override
        public MutableComponent head() {
            GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(("crown-settings:" + name).getBytes()), name);
            return Component.object(new PlayerSprite(ResolvableProfile.createResolved(profile), true));
        }
    }

    private final List<KillEntry> entries = new ArrayList<>();
    private final Motion.Glide shown = new Motion.Glide(300f, 1f);
    private long nextAt;
    private int turn;

    /** @param guiH height of the real screen: the distance from the top is shown in proportion to it */
    void draw(GuiGraphics g, int w, int h, float alpha, int guiH) {
        float on = shown.to(KillFeed.userEnabled ? 1f : 0f);
        if (!KillFeed.userEnabled) {
            entries.clear();
            Type.on(g, Type.title("Kill feed hidden"), w / 2f, h / 2f - 4, Ink.a(alpha * (1f - on), Ink.CREAM), Ink.NIGHT, Type.CENTER);
            return;
        }
        fight(Motion.now());
        KillFeedRenderer.draw(g, entries, self(), w, Math.round(KillFeed.positionY * h / (float) guiH));
    }

    private void fight(long now) {
        KillFeed.expire(entries);
        while (entries.size() > KillFeed.maxKills) entries.removeFirst();
        if (now < nextAt) return;
        entries.add(next());
        while (entries.size() > KillFeed.maxKills) entries.removeFirst();
        nextAt = now + (entries.size() < KillFeed.maxKills ? FILL_MS : NEXT_MS);
    }

    private KillEntry next() {
        PlayerRef me = new Pretend(self(), "blue");
        return switch (turn++ % 6) {
            case 0 -> kill("Marlow", "red", "tinyfern", "lime", 0);
            case 1 -> new KillEntry(new Pretend("OskarPlays", "orange"), me, KillMethod.MELEE, 2, false);
            case 2 -> new KillEntry(new Pretend("Nixie", "pink"), null, KillMethod.VOID, 0, false);
            case 3 -> new KillEntry(new Pretend("junebug_", "cyan"), me, KillMethod.RANGE, 3, false);
            case 4 -> kill("Kestrel9", "purple", "Marlow", "red", 0);
            default -> new KillEntry(me, new Pretend("Halcyon", "yellow"), KillMethod.MELEE, 4, false);
        };
    }

    private static KillEntry kill(String by, String team, String who, String whose, int streak) {
        return new KillEntry(new Pretend(who, whose), new Pretend(by, team), KillMethod.MELEE, streak, false);
    }

    private static String self() {
        return Minecraft.getInstance().getUser().getName();
    }
}
