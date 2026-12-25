package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;

/**
 * The race clock all of the game's times are read from. The server sends it every few seconds; between two readings it
 * runs on here, and stands still while the host has paused the event timer.
 */
final class GridRunnersClock {

    private double ms;
    private long reading = -1;
    private long last;

    void update(GameData data) {
        long now = Motion.now();
        long sent = data.all().l("c", 0);
        CrownState.Timer timer = CrownState.timer();
        boolean runs = !data.all().b("e", false) && timer.running();
        if (sent != reading) {
            reading = sent;
            ms = sent + (runs ? now - data.receivedAt() : 0);
        } else if (runs) {
            ms += now - last;
        }
        last = now;
    }

    long ms() {
        return (long) ms;
    }
}
