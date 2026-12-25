package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;

/**
 * Pretend data for the pieces being arranged. The real state stays in place the whole time and is only swapped out
 * while the editor measures or draws, so a running event goes on underneath and nobody else sees the pretend one.
 */
final class Preview {

    private static final long REFRESH = 250;

    /** The game of a demo that was already running, to pick up again afterwards. */
    private final String demoBefore = Demo.active() ? CrownState.event().game() : null;
    private CrownState.Snapshot pretend;
    private long refreshed;
    private boolean inside;

    void show(String game) {
        CrownState.Snapshot real = CrownState.snapshot();
        try {
            CrownState.quietly(() -> {
                Demo.start(game);
                pretend = CrownState.snapshot();
                Demo.stop();
            });
        } finally {
            CrownState.restore(real);
        }
        refreshed = Motion.now();
    }

    void run(Runnable work) {
        if (inside) {
            work.run();
            return;
        }
        CrownState.Snapshot real = CrownState.snapshot();
        inside = true;
        CrownState.restore(pretend);
        Demo.previewing(true);
        try {
            if (Motion.now() - refreshed > REFRESH) refresh();
            work.run();
        } finally {
            Demo.previewing(false);
            CrownState.restore(real);
            inside = false;
        }
    }

    private void refresh() {
        refreshed = Motion.now();
        CrownState.quietly(Demo::push);
        pretend = CrownState.snapshot();
    }

    /** Nothing is picked up when the player was sent off the server meanwhile: the state is empty by then. */
    void close() {
        if (demoBefore != null && CrownState.known()) Demo.start(demoBefore);
    }
}
