package com.github.NGoedix.videoplayer.ready;

import com.github.NGoedix.videoplayer.state.GameData;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.resources.language.I18n;

import java.util.ArrayList;
import java.util.List;

/**
 * A mod or key of this client that the event has something to say about, in the staff's words.
 *
 * @param name   what the player knows it by, "" when the staff keeps that to itself
 * @param action what is asked: "remove", "ask" (talk to the staff first) or "info"
 */
record Flagged(String name, String reason, String action) {

    private static final int MOST = 12;

    static List<Flagged> read(GameData.Bag shot) {
        List<Flagged> out = new ArrayList<>();
        for (GameData.Bag item : shot.bags("items")) {
            if (out.size() == MOST) break;
            out.add(new Flagged(shownName(item.s("name", "")), item.s("reason", ""), item.s("action", "ask")));
        }
        return out;
    }

    /** The server knows ids ("easy-freecam"); the mod list says "Easy Freecam". */
    private static String shownName(String id) {
        if (id.startsWith("key.")) return I18n.exists(id) ? I18n.get(id) : id;
        return FabricLoader.getInstance().getModContainer(id).map(m -> m.getMetadata().getName()).orElse(id);
    }
}
