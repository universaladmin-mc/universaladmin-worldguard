package dev.universaladmin.worldguard.action;

import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;

/** @param shown the region as staff saw it, with the priority it had */
public record SetPriorityInput(Region shown, int priority) {

    public RegionKey region() {
        return shown.key();
    }
}
