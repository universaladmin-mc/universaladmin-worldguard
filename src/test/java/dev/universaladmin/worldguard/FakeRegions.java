package dev.universaladmin.worldguard;

import dev.universaladmin.worldguard.region.Change;
import dev.universaladmin.worldguard.region.FlagInfo;
import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.InvalidFlagValueException;
import dev.universaladmin.worldguard.region.People;
import dev.universaladmin.worldguard.region.Person;
import dev.universaladmin.worldguard.region.Place;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.Region.Point;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.RegionWorld;
import dev.universaladmin.worldguard.region.Regions;
import dev.universaladmin.worldguard.region.Role;
import dev.universaladmin.worldguard.region.Situation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/** Regions in memory, instead of WorldGuard. Changes complain when they come from the wrong thread. */
public final class FakeRegions implements Regions {

    private final TestScheduler scheduler;
    private final Map<RegionKey, Region> regions = new TreeMap<>((a, b) -> (a.world() + "/" + a.id()).compareTo(b.world() + "/" + b.id()));
    private final Map<String, FlagInfo> flags = new TreeMap<>();
    /** How often somebody asked for all ids. */
    public int reads;

    public FakeRegions(TestScheduler scheduler) {
        this.scheduler = scheduler;
        flag(new FlagInfo("pvp", FlagInfo.Type.STATE, List.of("allow", "deny"), "all"));
        flag(new FlagInfo("build", FlagInfo.Type.STATE, List.of("allow", "deny"), "all"));
        flag(new FlagInfo("greeting", FlagInfo.Type.TEXT, List.of(), "all"));
        flag(new FlagInfo("heal-delay", FlagInfo.Type.NUMBER, List.of(), "all"));
        flag(new FlagInfo("teleport", FlagInfo.Type.LOCATION, List.of(), null));
        flag(new FlagInfo("shop-owner", FlagInfo.Type.ORPHANED, List.of(), null));
    }

    private void flag(FlagInfo flag) {
        flags.put(flag.name(), flag);
    }

    public RegionKey region(String world, String id, int priority, String parent) {
        RegionKey key = new RegionKey(world, id);
        regions.put(key, new Region(key, Region.Shape.CUBOID, new Point(0, 60, 0), new Point(15, 80, 15), List.of(), priority, parent,
                People.NOBODY, People.NOBODY, Map.of(), false));
        return key;
    }

    /** What {@code /rg redefine} does, and what is left of a region that somebody deletes and makes again somewhere else. */
    public void move(RegionKey key, int blocks) {
        Region region = regions.get(key);
        regions.put(key, new Region(key, region.shape(), new Point(region.min().x() + blocks, 60, 0), new Point(region.max().x() + blocks, 80, 15),
                region.corners(), region.priority(), region.parent(), region.owners(), region.members(), region.flags(), false));
    }

    @Override
    public List<RegionWorld> worlds() {
        return regions.keySet().stream().map(RegionKey::world).distinct().map(world -> world(world).orElseThrow()).toList();
    }

    @Override
    public Optional<RegionWorld> world(String name) {
        return Optional.of(new RegionWorld(name, RegionWorld.State.ON,
                (int) regions.keySet().stream().filter(key -> key.world().equals(name)).count(), false));
    }

    @Override
    public List<String> ids(String world) {
        reads++;
        offMainThread();
        return regions.keySet().stream().filter(key -> key.world().equals(world)).map(RegionKey::id).toList().reversed();
    }

    @Override
    public List<RegionKey> of(UUID player) {
        offMainThread();
        return regions.values().stream().filter(region -> region.owners().players().contains(player) || region.members().players().contains(player))
                .map(Region::key).toList();
    }

    @Override
    public List<String> children(RegionKey region) {
        offMainThread();
        return regions.values().stream().filter(other -> region.id().equals(other.parent())).map(other -> other.key().id()).toList();
    }

    @Override
    public Optional<Region> find(RegionKey region) {
        if (region.global()) {
            return Optional.of(regions.getOrDefault(region, new Region(region, Region.Shape.NONE, null, null, List.of(), 0, null,
                    People.NOBODY, People.NOBODY, Map.of(), false)));
        }
        return Optional.ofNullable(regions.get(region));
    }

    @Override
    public boolean exists(RegionKey region) {
        return region.global() || regions.containsKey(region);
    }

    @Override
    public List<FlagInfo> flags() {
        return List.copyOf(flags.values());
    }

    @Override
    public Optional<FlagInfo> flag(String name) {
        return Optional.ofNullable(flags.get(name));
    }

    @Override
    public Situation at(UUID player, Place place, boolean here) {
        return new Situation(place, here, RegionWorld.State.ON, here ? false : null, false, List.of(), List.of());
    }

    @Override
    public boolean contains(RegionKey region, int x, int y, int z) {
        return exists(region);
    }

    @Override
    public Optional<Place> teleportFlag(RegionKey region) {
        return Optional.empty();
    }

    @Override
    public Change setFlag(RegionKey key, String flag, String value, String group, UUID sender) throws InvalidFlagValueException {
        onMainThread();
        if (flag.equals("heal-delay") && value != null && !value.matches("\\d+")) {
            throw new InvalidFlagValueException("Not a number: " + value);
        }
        if (flag.equals("teleport") && sender == null) {
            throw InvalidFlagValueException.notInThatWorld();
        }
        Region region = find(key).orElseThrow();
        Map<String, FlagValue> all = new TreeMap<>(region.flags());
        FlagValue after = value == null ? null : new FlagValue(value, group);
        FlagValue before = after == null ? all.remove(flag) : all.put(flag, after);
        put(region, region.priority(), region.owners(), region.members(), all);
        return new Change(before == null ? null : before.toString(), after == null ? null : after.toString());
    }

    @Override
    public Change setPriority(RegionKey key, int priority) {
        onMainThread();
        Region region = find(key).orElseThrow();
        put(region, priority, region.owners(), region.members(), region.flags());
        return new Change(Integer.toString(region.priority()), Integer.toString(priority));
    }

    @Override
    public void add(RegionKey key, Role role, Person person) {
        change(key, role, person, true);
    }

    @Override
    public void remove(RegionKey key, Role role, Person person) {
        change(key, role, person, false);
    }

    private void change(RegionKey key, Role role, Person person, boolean add) {
        onMainThread();
        Region region = find(key).orElseThrow();
        People before = region.people(role);
        People after = switch (person) {
            case Person.Known known -> new People(with(before.players(), known.id(), add), before.names(), before.groups());
            case Person.Named named -> new People(before.players(), with(before.names(), named.name(), add), before.groups());
            case Person.Group group -> new People(before.players(), before.names(), with(before.groups(), group.name(), add));
        };
        put(region, region.priority(), role == Role.OWNER ? after : region.owners(), role == Role.MEMBER ? after : region.members(), region.flags());
    }

    private static <T> Set<T> with(Collection<T> before, T value, boolean add) {
        Set<T> after = new HashSet<>(before);
        if (add) {
            after.add(value);
        } else {
            after.remove(value);
        }
        return after;
    }

    @Override
    public void delete(RegionKey region) {
        offMainThread();
        regions.remove(region);
        for (Region child : new ArrayList<>(regions.values())) {
            if (region.id().equals(child.parent())) {
                regions.put(child.key(), new Region(child.key(), child.shape(), child.min(), child.max(), child.corners(), child.priority(), null,
                        child.owners(), child.members(), child.flags(), false));
            }
        }
    }

    private void put(Region region, int priority, People owners, People members, Map<String, FlagValue> flags) {
        regions.put(region.key(), new Region(region.key(), region.shape(), region.min(), region.max(), region.corners(), priority, region.parent(),
                owners, members, flags, region.temporary()));
    }

    private void onMainThread() {
        if (!scheduler.mainThread) {
            throw new IllegalStateException("A change off the main thread");
        }
    }

    private void offMainThread() {
        if (scheduler.mainThread) {
            throw new IllegalStateException("Something slow on the main thread");
        }
    }
}
