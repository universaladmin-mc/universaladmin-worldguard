package dev.universaladmin.worldguard.action;

import dev.universaladmin.worldguard.region.RegionKey;

public record SetPriorityInput(RegionKey region, int priority) {
}
