package com.github.NGoedix.videoplayer.records;

/**
 * One result of one game you played.
 *
 * @param at    when, in epoch milliseconds
 * @param event the event's name, may be empty
 * @param run   which game of which event it was: the same game handed in twice counts once
 */
public record Mark(long value, long at, String event, String map, String run) {}
