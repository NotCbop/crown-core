package com.github.NGoedix.videoplayer.tab;

import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

import java.util.HashMap;
import java.util.Map;

/** Remembers how names were shortened: forty of them are drawn every frame. */
final class Words {

    private record Key(String text, FontDescription font, int width) {}

    private static final int LIMIT = 600;

    private final Map<Key, Component> known = new HashMap<>();

    Component fit(String text, FontDescription font, int width) {
        if (known.size() > LIMIT) known.clear();
        return known.computeIfAbsent(new Key(text, font, width), k -> Type.fit(k.text(), k.font(), Math.max(8, k.width())));
    }
}
