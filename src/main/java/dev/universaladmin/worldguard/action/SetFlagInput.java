package dev.universaladmin.worldguard.action;

import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;

/**
 * @param shown the region as staff saw it: what the flag was there has to be right still
 * @param value {@code null} takes the flag off the region
 * @param group whom it counts for, {@code null} for the flag's usual group
 */
public record SetFlagInput(Region shown, String flag, String value, String group) {

    public RegionKey region() {
        return shown.key();
    }

    /** What the flag was, {@code null} if it was not set. */
    public FlagValue before() {
        return shown.flags().get(flag);
    }

    public FlagValue after() {
        return value == null ? null : new FlagValue(value, group);
    }

    /** The new value in one line, {@code null} if the flag is taken off. */
    public String text() {
        return value == null ? null : after().toString();
    }
}
