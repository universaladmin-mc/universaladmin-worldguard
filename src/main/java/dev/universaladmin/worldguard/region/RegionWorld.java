package dev.universaladmin.worldguard.region;

/**
 * A loaded world and what WorldGuard has for it.
 *
 * @param regions     how many regions there are, without {@code __global__}
 * @param savingFails whether WorldGuard could not write the regions of this world the last time it tried
 */
public record RegionWorld(String name, State state, int regions, boolean savingFails) {

    public enum State {
        ON,
        /** Regions are switched off in WorldGuard's configuration of this world: nothing is protected. */
        OFF,
        /** WorldGuard could not load the regions of this world: it denies everything there. */
        BROKEN
    }
}
