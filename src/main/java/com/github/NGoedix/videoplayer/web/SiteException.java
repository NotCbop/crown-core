package com.github.NGoedix.videoplayer.web;

/** Why the website could not be read, worded for the player: the message is shown as it is. */
public final class SiteException extends Exception {

    static final String OFFLINE = "Can't reach the Crown website. Check your internet.";
    static final String BUSY = "The Crown website is busy. Try again in a minute.";
    static final String CHANGED = "The Crown website has changed. Update CrownCore to see this.";
    static final String NO_EVENT = "That event isn't on the Crown website.";

    SiteException(String message) {
        super(message, null, false, false);
    }
}
