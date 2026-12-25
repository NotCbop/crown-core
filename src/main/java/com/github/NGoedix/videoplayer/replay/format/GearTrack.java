package com.github.NGoedix.videoplayer.replay.format;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What somebody held and wore, by slot (in the order of {@code EquipmentSlot}: main hand, off hand, feet, legs, chest, head). */
final class GearTrack {

    static final int SLOTS = 6;

    private Samples slots = new Samples(SLOTS);
    private final List<Gear> kinds = new ArrayList<>(List.of(Gear.NONE));
    private final Map<Gear, Integer> ids = new HashMap<>(Map.of(Gear.NONE, 0));
    private final int[] now = new int[SLOTS];

    void set(int tick, int slot, Gear gear) {
        Integer id = ids.get(gear);
        if (id == null) {
            id = kinds.size();
            kinds.add(gear);
            ids.put(gear, id);
        }
        now[slot] = id;
        slots.add(tick, now);
    }

    Gear get(int tick, int slot) {
        int row = slots.row(tick);
        return row < 0 || slot < 0 || slot >= SLOTS ? Gear.NONE : kinds.get(slots.get(row, slot));
    }

    void write(Bytes out) {
        out.varint(kinds.size());
        for (Gear g : kinds) {
            out.text(g.id());
            out.u8(g.glint() ? 1 : 0);
            out.text(g.look());
        }
        slots.write(out);
    }

    static GearTrack read(Bytes in) throws IOException {
        GearTrack t = new GearTrack();
        t.kinds.clear();
        int n = in.count(1);
        in.charge(n * 40L);
        for (int i = 0; i < n; i++) t.kinds.add(new Gear(in.text(), in.u8() != 0, in.text()));
        t.slots = Samples.read(in, SLOTS);
        for (int r = 0; r < t.slots.size(); r++) {
            for (int s = 0; s < SLOTS; s++) {
                int id = t.slots.get(r, s);
                if (id < 0 || id >= n) throw new IOException("Broken item in replay");
            }
        }
        return t;
    }
}
