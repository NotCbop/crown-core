package com.github.NGoedix.videoplayer.client;

import com.github.NGoedix.videoplayer.hud.Gallery;
import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.HudLayout;
import com.github.NGoedix.videoplayer.hud.Notices;
import com.github.NGoedix.videoplayer.hud.games.GameHuds;
import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.events.EventBrowser;
import com.github.NGoedix.videoplayer.hud.edit.HudEditor;
import com.github.NGoedix.videoplayer.media.ServerMedia;
import com.github.NGoedix.videoplayer.moments.Moments;
import com.github.NGoedix.videoplayer.pause.CrownPause;
import com.github.NGoedix.videoplayer.profile.Profiles;
import com.github.NGoedix.videoplayer.ready.ReadyCheck;
import com.github.NGoedix.videoplayer.recap.Recap;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import com.github.NGoedix.videoplayer.replay.record.Recorder;
import com.github.NGoedix.videoplayer.replay.ui.Replays;
import com.github.NGoedix.videoplayer.settings.Settings;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import com.github.NGoedix.videoplayer.tab.TabBoard;
import com.github.NGoedix.videoplayer.team.TeamPanel;
import com.github.NGoedix.videoplayer.update.UpdateNotice;

/** Starts everything that is new in CrownCore 2. The order matters twice: HUD pieces draw, and pages are listed, in it. */
public final class Features {

    private Features() {}

    public static void register() {
        CrownConfig.load();
        HudLayout.load();
        Art.register();
        CrownState.register();
        Demo.register();
        CrownKeys.register();
        GameHuds.register();
        Gallery.register();
        TeamPanel.register();
        Moments.register();
        PersonalBests.register();
        Spectate.register();
        TabBoard.register();
        Recap.register();
        ServerMedia.register();
        CrownPause.register();
        EventBrowser.register();
        Profiles.register();
        Recorder.register();
        ReplayPlayer.register();
        Replays.register();
        ReadyCheck.register();
        Settings.register();
        HudEditor.register();
        StreamerMode.register();
        UpdateNotice.register();
        Hud.register();
        Notices.register();
        CrownCommand.register();
    }
}
