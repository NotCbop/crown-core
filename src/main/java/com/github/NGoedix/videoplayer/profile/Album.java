package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** One open album: whose it is, what is known, and which stickers are being stuck in right now. */
final class Album {

    private static final long NEXT_STICKER_MS = 130;

    final UUID id;
    final String name;
    /** Your own; only yours shows deeds and gets new stickers stuck in before your eyes. */
    final boolean own;
    private final boolean sample;
    private final Set<String> stuck = new HashSet<>();
    private final Map<String, Long> sticking = new HashMap<>();
    private final Set<String> heard = new HashSet<>();

    /** Null until the first data is there. */
    Career career;
    /** Your own career to compare with; null in your own album or before it is known. */
    Career you;
    /** When {@link #career} first appeared, for counting numbers up. */
    long since;
    private Set<String> earned = Set.of();

    Album(UUID id, String name, boolean own, boolean sample) {
        this.id = id;
        this.name = name;
        this.own = own;
        this.sample = sample;
        if (own && !sample) stuck.addAll(AlbumStore.stuck(id));
    }

    void update(Career fresh) {
        if (career == null) since = Motion.now();
        career = fresh;
        earned = fresh.earned();
    }

    /** The demo starts with an album that is only missing its newest stickers. */
    void alreadyStuck(Set<String> ids) {
        stuck.addAll(ids);
    }

    boolean has(Sticker s) {
        return earned.contains(s.id());
    }

    /** Earned, but not in the album yet. */
    boolean waiting(Sticker s) {
        return own && has(s) && !stuck.contains(s.id()) && !sticking.containsKey(s.id());
    }

    boolean waiting(List<Sticker> stickers) {
        for (Sticker s : stickers) if (waiting(s)) return true;
        return false;
    }

    /** 0..1 of how far a sticker is on the page; sounds as each one lands. */
    float on(Sticker s, long now) {
        if (!has(s)) return 0f;
        Long start = sticking.get(s.id());
        if (start == null) return waiting(s) ? 0f : 1f;
        if (now < start) return 0f;
        if (now - start > 90 && heard.add(s.id())) Sfx.event("sticker", 0.94f + 0.04f * (heard.size() % 4));
        return Motion.progress(now, start, 0, StickerArt.STICK_MS);
    }

    /** The page with these stickers came to rest: new ones go in one after the other. */
    void stick(List<Sticker> stickers, long now) {
        long at = now + 250;
        Set<String> fresh = new HashSet<>();
        for (Sticker s : stickers) {
            if (!waiting(s)) continue;
            sticking.put(s.id(), at);
            fresh.add(s.id());
            at += NEXT_STICKER_MS;
        }
        if (!fresh.isEmpty() && !sample) AlbumStore.stick(id, fresh);
    }

    int count(List<Sticker> stickers) {
        int n = 0;
        for (Sticker s : stickers) if (has(s)) n++;
        return n;
    }

    int count() {
        return earned.size();
    }

    int total() {
        return Sticker.ALL.size() - (own ? 0 : Sticker.DEEDS.size());
    }
}
