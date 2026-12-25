package com.github.NGoedix.videoplayer.web;

/** The final between two teams, first to three. The teams are colour ids ("blue"). */
public record Dodgebolt(String first, int firstWins, String second, int secondWins) {

    /** Colour id of the champions, "" on an unfinished draw. */
    public String winner() {
        return firstWins == secondWins ? "" : firstWins > secondWins ? first : second;
    }
}
