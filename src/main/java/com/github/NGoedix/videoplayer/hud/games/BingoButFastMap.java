package com.github.NGoedix.videoplayer.hud.games;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Your team's stamps as they are on the bingo map in your hand. In the final game the server sends nobody's stamps (a
 * team's share of the tiles is its coins), but you may of course look at your own card.
 */
final class BingoButFastMap {

    /** The tick the plugin's map puts on a finished tile, a character of the pack's {@code mcc:bingo} font. */
    private static final String TICK = "\uE0FF";
    /** The map is 128 px: 2 px of frame, then five 24 px tiles with 1 px between them. */
    private static final int FRAME = 2, STEP = 25;
    private static final long REREAD_MS = 250;

    private long readAt;
    private int stamps = -1;

    /** One bit per tile, or -1 when you carry no card. */
    int stamps(long now) {
        if (now - readAt < REREAD_MS) return stamps;
        readAt = now;
        stamps = read();
        return stamps;
    }

    private static int read() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return -1;
        int found = card(mc, mc.player.getOffhandItem());
        for (int i = 0; found < 0 && i < mc.player.getInventory().getContainerSize(); i++) {
            found = card(mc, mc.player.getInventory().getItem(i));
        }
        return found;
    }

    private static int card(Minecraft mc, ItemStack stack) {
        MapId id = stack.get(DataComponents.MAP_ID);
        MapItemSavedData map = id == null ? null : mc.level.getMapData(id);
        if (map == null) return -1;
        int mask = 0, captions = 0;
        for (MapDecoration mark : map.getDecorations()) {
            if (mark.name().isEmpty()) continue;
            captions++;
            if (!TICK.equals(mark.name().get().getString())) continue;
            int column = Math.floorDiv((mark.x() + 128) / 2 - FRAME, STEP), row = Math.floorDiv((mark.y() + 128) / 2 - FRAME, STEP);
            if (column >= 0 && column < 5 && row >= 0 && row < 5) mask |= 1 << row * 5 + column;
        }
        return captions == 0 ? -1 : mask;
    }
}
