package dev.universaladmin.worldguard.action;

import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.RegionKey;

/**
 * @param value {@code null} takes the flag off the region
 * @param group whom it counts for, {@code null} for the flag's usual group
 */
public record SetFlagInput(RegionKey region, String flag, String value, String group) {

    /** The new value in one line, {@code null} if the flag is taken off. */
    public String shown() {
        return value == null ? null : new FlagValue(value, group).toString();
    }
}
