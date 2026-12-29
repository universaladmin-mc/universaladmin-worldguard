package dev.universaladmin.worldguard.region;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Everything this extension wants from WorldGuard, in its own words - so that the rest of it works without a server and
 * without WorldGuard in the tests.
 *
 * <p>What reads single regions belongs on the main thread, like everything that changes something: WorldGuard changes its
 * regions there itself. What goes through all regions of a world says so and belongs off the main thread. Changes are
 * saved by WorldGuard on its own, within half a minute and when the server stops.
 */
public interface Regions {

    /** The loaded worlds in the server's order. */
    List<RegionWorld> worlds();

    Optional<RegionWorld> world(String name);

    /** The id of every region of a world in no particular order, without {@code __global__}. Goes through all of them; any thread. */
    List<String> ids(String world);

    /** Every region that names somebody as owner or member itself. Goes through all of them; any thread. */
    List<RegionKey> of(UUID player);

    /** The ids of the regions that inherit from this one directly, sorted. Goes through all of them; any thread. */
    List<String> children(RegionKey region);

    /** {@code __global__} is always there: WorldGuard makes it as soon as something is set on it. */
    Optional<Region> find(RegionKey region);

    boolean exists(RegionKey region);

    /** Every flag there is, also those of other plugins, by name. */
    List<FlagInfo> flags();

    Optional<FlagInfo> flag(String name);

    /**
     * Asks WorldGuard about {@code player}.
     *
     * @param here {@code false} for somebody who is not on the server - or whose being there must not be noticed: the
     *             answer then only has what is known about somebody who is offline
     */
    Situation at(UUID player, Place place, boolean here);

    boolean contains(RegionKey region, int x, int y, int z);

    /** Where the region's own {@code teleport} flag leads, if it is set. */
    Optional<Place> teleportFlag(RegionKey region);

    /**
     * @param value  what somebody typed or chose, {@code null} takes the flag off the region
     * @param group  one of {@link FlagInfo#GROUPS} or {@code null} for the usual one
     * @param sender whose position "here" is, {@code null} for the console
     */
    Change setFlag(RegionKey region, String flag, String value, String group, UUID sender) throws InvalidFlagValueException;

    Change setPriority(RegionKey region, int priority);

    /** Adds somebody to the owners or members. */
    void add(RegionKey region, Role role, Person person);

    void remove(RegionKey region, Role role, Person person);

    /** Removes the region; what inherited from it stays and inherits from nothing any more. */
    void delete(RegionKey region);
}
