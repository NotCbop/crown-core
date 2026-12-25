package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.killfeed.KillEntry;
import com.github.NGoedix.videoplayer.killfeed.KillFeed;
import com.github.NGoedix.videoplayer.killfeed.KillFeedRenderer;
import com.github.NGoedix.videoplayer.killfeed.KillMethod;
import com.github.NGoedix.videoplayer.killfeed.PlayerRef;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.Teams;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.world.item.component.ResolvableProfile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * The kill feed, with three made-up kills. It holds on to one side of the screen: a spot's {@code x} is the gap to the
 * left edge, or for the right side minus the gap minus one.
 */
final class KillFeedElement extends Element {

    private final List<KillEntry> sample;
    private Spot saved = spot();

    KillFeedElement() {
        super("killfeed", "Kill feed");
        PlayerRef me = new Pretend(Minecraft.getInstance().getUser().getName(), "blue");
        sample = List.of(
                new KillEntry(new Pretend("Marlow", "red"), me, KillMethod.MELEE, 2, false),
                new KillEntry(new Pretend("Kestrel9", "lime"), new Pretend("junebug_", "orange"), KillMethod.RANGE, 1, false),
                new KillEntry(new Pretend("Nixie", "pink"), null, KillMethod.VOID, 0, false));
    }

    /** A made-up player: gets a default face instead of having the name looked up online. */
    private static final class Pretend extends PlayerRef {
        private final ResolvableProfile profile;

        Pretend(String name, String team) {
            super(name, Teams.look(team).rgb());
            profile = ResolvableProfile.createResolved(
                    new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name));
        }

        @Override
        public MutableComponent head() {
            return Component.object(new PlayerSprite(profile, true));
        }
    }

    @Override
    boolean fades() {
        return false;
    }

    @Override
    boolean measure(int guiW, int guiH) {
        w = KillFeedRenderer.width(sample);
        h = KillFeedRenderer.height(sample);
        x = KillFeed.rightSide ? guiW - w - KillFeed.marginX : KillFeed.marginX;
        y = KillFeed.positionY;
        return w > 0f;
    }

    @Override
    void draw(GuiGraphics g, float alpha, long now) {
        KillFeedRenderer.draw(g, sample);
    }

    @Override
    void moveTo(float left, float top, int guiW, int guiH) {
        KillFeed.rightSide = left + w / 2f > guiW / 2f;
        float gap = KillFeed.rightSide ? guiW - left - w : left;
        KillFeed.marginX = Math.round(clamp(gap, 0, (float) CrownConfig.killFeedMargin.max));
        KillFeed.positionY = Math.round(clamp(top, 0, Math.min((float) CrownConfig.killFeedTop.max, guiH - h)));
        measure(guiW, guiH);
    }

    @Override
    float size() {
        return KillFeed.scale;
    }

    @Override
    void size(float value) {
        KillFeed.scale = percent(value) / 100f;
        w = KillFeedRenderer.width(sample);
        h = KillFeedRenderer.height(sample);
    }

    private static int percent(float size) {
        return Math.round(clamp(size * 100f, (float) CrownConfig.killFeedSize.min, (float) CrownConfig.killFeedSize.max));
    }

    @Override
    boolean on() {
        return KillFeed.userEnabled;
    }

    @Override
    Spot spot() {
        return new Spot(KillFeed.rightSide ? -1 - KillFeed.marginX : KillFeed.marginX, KillFeed.positionY, KillFeed.scale, KillFeed.userEnabled);
    }

    @Override
    void spot(Spot s) {
        KillFeed.rightSide = s.x() < 0f;
        KillFeed.marginX = Math.round(clamp(s.x() < 0f ? -1f - s.x() : s.x(), 0, (float) CrownConfig.killFeedMargin.max));
        KillFeed.positionY = Math.round(clamp(s.y(), 0, (float) CrownConfig.killFeedTop.max));
        KillFeed.scale = percent(s.scale()) / 100f;
        KillFeed.userEnabled = s.on();
    }

    @Override
    Spot home() {
        return new Spot(-1 - CrownConfig.killFeedMargin.fallback, CrownConfig.killFeedTop.fallback, 1f, true);
    }

    @Override
    void save() {
        if (spot().same(saved)) return;
        boolean switched = saved.on() != KillFeed.userEnabled;
        saved = spot();
        CrownConfig.killFeedSide.set(KillFeed.rightSide ? 0 : 1);
        CrownConfig.killFeedMargin.set(KillFeed.marginX);
        CrownConfig.killFeedTop.set(KillFeed.positionY);
        CrownConfig.killFeedSize.set(percent(KillFeed.scale));
        if (switched) KillFeed.setUserEnabled(KillFeed.userEnabled);
    }
}
