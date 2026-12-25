package com.github.NGoedix.videoplayer.web;

/** The final between two teams, first to three. Ids are colours ("blue"); names are the event's own (seasonal ones too). */
public record Dodgebolt(String first, String firstName, int firstWins, String second, String secondName, int secondWins) {

    /** Colour id of the champions, "" on an unfinished draw. */
    public String winner() {
        return firstWins == secondWins ? "" : firstWins > secondWins ? first : second;
    }

    public String winnerName() {
        return firstWins == secondWins ? "" : firstWins > secondWins ? firstName : secondName;
    }

    public String loser() {
        return firstWins == secondWins ? "" : firstWins > secondWins ? second : first;
    }

    /** The score with the winner first, "3-1". */
    public String score() {
        return Math.max(firstWins, secondWins) + "-" + Math.min(firstWins, secondWins);
    }
}
