package dev.universaladmin.worldguard.region;

/**
 * Which region: its id is only unique in its world. Regions are always looked up again by this - WorldGuard replaces
 * every region object when it loads its files again.
 */
public record RegionKey(String world, String id) {

    /** The region that stands for everything in a world that no other region covers. */
    public static final String GLOBAL = "__global__";

    public boolean global() {
        return GLOBAL.equals(id);
    }
}
