package com.github.NGoedix.videoplayer.moments;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.state.CrownState;

import java.util.List;
import java.util.UUID;

/**
 * One thing worth a banner, with its words already chosen. Everything is copied when it arrives, because the round (and
 * with it who is standing) can be over before its turn comes.
 *
 * @param team  whose colour it wears, null for none
 * @param other the second team of the story: the one that was passed, or that did the wiping; may be null
 * @param value the number of the story (opponents in a clutch), or 0
 * @param faces the team's members, the hero first when there is one
 * @param big   about this very player: drawn larger
 */
record Moment(Kind kind, CrownState.Team team, CrownState.Team other, UUID player, String name, String title, String text,
              int value, List<Face> faces, boolean big, int priority, long at) {

    /** A teammate in the little group picture. */
    record Face(UUID id, String name, boolean standing) {}

    /** What the picture in front looks like and how it sounds. Higher {@code rank} goes first. */
    enum Kind {
        TEAM_WIPE("team_wipe", "moment_team_wipe", 3),
        LAST_STANDING("last_standing", "moment_last_standing", 8),
        CLUTCH("clutch", "moment_clutch", 6),
        FLAWLESS("flawless", "moment_flawless", 5),
        ROUND_WIN("round_win", "round_win", 5),
        PERSONAL_BEST("personal_best", "moment_personal_best", 4),
        OVERTAKE("overtake", "moment_overtake", 2);

        final String id;
        final String cue;
        final int rank;

        Kind(String id, String cue, int rank) {
            this.id = id;
            this.cue = cue;
            this.rank = rank;
        }

        static Kind of(String id) {
            for (Kind k : values()) if (k.id.equals(id)) return k;
            return null;
        }
    }

    int rgb() {
        return team == null ? Ink.ROYAL : team.rgb();
    }

    /** It is about the player's own team, or about them. */
    boolean mine() {
        CrownState.Team own = CrownState.myTeam();
        return big || own != null && team != null && own.id().equals(team.id());
    }
}
