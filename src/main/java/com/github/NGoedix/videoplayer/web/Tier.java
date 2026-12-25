package com.github.NGoedix.videoplayer.web;

/** The website's Bar Score tiers. The raw score decides, not the rounded one that is shown. */
public enum Tier {
    S_PLUS("S+", 85, 0xFDE047), S("S", 70, 0xFACC15), A("A", 60, 0xA78BFA), B("B", 50, 0x60A5FA),
    C("C", 40, 0x34D399), D("D", 30, 0xFB923C), F("F", 0, 0xF87171), UNRANKED("", 0, 0x94A3B8);

    public final String letter;
    public final int min;
    public final int rgb;

    Tier(String letter, int min, int rgb) {
        this.letter = letter;
        this.min = min;
        this.rgb = rgb;
    }

    static Tier of(double score) {
        for (Tier t : values()) if (score >= t.min) return t;
        return F;
    }
}
