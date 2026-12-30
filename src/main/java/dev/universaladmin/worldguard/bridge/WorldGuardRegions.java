package dev.universaladmin.worldguard.bridge;

import com.sk89q.wepif.PermissionsResolverManager;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.Vector3;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldedit.world.World;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.domains.DefaultDomain;
import com.sk89q.worldguard.internal.platform.WorldGuardPlatform;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.flags.BooleanFlag;
import com.sk89q.worldguard.protection.flags.EnumFlag;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.FlagContext;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.InvalidFlagFormat;
import com.sk89q.worldguard.protection.flags.LocationFlag;
import com.sk89q.worldguard.protection.flags.MapFlag;
import com.sk89q.worldguard.protection.flags.NumberFlag;
import com.sk89q.worldguard.protection.flags.RegionGroup;
import com.sk89q.worldguard.protection.flags.RegionGroupFlag;
import com.sk89q.worldguard.protection.flags.RegistryFlag;
import com.sk89q.worldguard.protection.flags.SetFlag;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.StringFlag;
import com.sk89q.worldguard.protection.flags.VectorFlag;
import com.sk89q.worldguard.protection.flags.registry.UnknownFlag;
import com.sk89q.worldguard.protection.managers.RegionManager;
import com.sk89q.worldguard.protection.managers.RemovalStrategy;
import com.sk89q.worldguard.protection.regions.GlobalProtectedRegion;
import com.sk89q.worldguard.protection.regions.ProtectedPolygonalRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import dev.universaladmin.worldguard.region.Answer;
import dev.universaladmin.worldguard.region.Change;
import dev.universaladmin.worldguard.region.FlagInfo;
import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.InvalidFlagValueException;
import dev.universaladmin.worldguard.region.People;
import dev.universaladmin.worldguard.region.Person;
import dev.universaladmin.worldguard.region.Place;
import dev.universaladmin.worldguard.region.Question;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.RegionWorld;
import dev.universaladmin.worldguard.region.Regions;
import dev.universaladmin.worldguard.region.Role;
import dev.universaladmin.worldguard.region.Situation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/** {@link Regions} from the WorldGuard that runs on this server. The only class besides {@link Decisions} that knows it. */
public final class WorldGuardRegions implements Regions {

    /** More values than this are typed, not chosen from a list. */
    private static final int MOST_CHOICES = 16;

    private final Logger logger;
    private final AtomicBoolean saidNoGroups = new AtomicBoolean();

    public WorldGuardRegions(Logger logger) {
        this.logger = logger;
    }

    @Override
    public List<RegionWorld> worlds() {
        return Bukkit.getWorlds().stream().map(WorldGuardRegions::describe).toList();
    }

    @Override
    public Optional<RegionWorld> world(String name) {
        return Optional.ofNullable(Bukkit.getWorld(name)).map(WorldGuardRegions::describe);
    }

    private static RegionWorld describe(org.bukkit.World world) {
        RegionManager manager = container().get(BukkitAdapter.adapt(world));
        if (manager == null) {
            return new RegionWorld(world.getName(), state(BukkitAdapter.adapt(world), null), 0, false);
        }
        int regions = manager.size() - (manager.hasRegion(RegionKey.GLOBAL) ? 1 : 0);
        return new RegionWorld(world.getName(), RegionWorld.State.ON, regions, container().getSaveFailures().contains(manager));
    }

    private static RegionWorld.State state(World world, RegionManager manager) {
        if (!platform().getGlobalStateManager().get(world).useRegions) {
            return RegionWorld.State.OFF;
        }
        return manager == null ? RegionWorld.State.BROKEN : RegionWorld.State.ON;
    }

    @Override
    public List<String> ids(String world) {
        return manager(world).map(manager -> manager.getRegions().keySet().stream()
                .filter(id -> !id.equals(RegionKey.GLOBAL)).toList()).orElse(List.of());
    }

    @Override
    public List<RegionKey> of(UUID player) {
        List<RegionKey> found = new ArrayList<>();
        for (RegionManager manager : container().getLoaded()) {
            manager.getRegions().values().stream()
                    .filter(region -> region.getOwners().contains(player) || region.getMembers().contains(player))
                    .map(region -> new RegionKey(manager.getName(), region.getId()))
                    .forEach(found::add);
        }
        found.sort(Comparator.comparing(RegionKey::world).thenComparing(RegionKey::id));
        return found;
    }

    @Override
    public List<String> children(RegionKey key) {
        return manager(key.world()).map(manager -> manager.getRegions().values().stream()
                .filter(region -> region.getParent() != null && region.getParent().getId().equals(key.id()))
                .map(ProtectedRegion::getId).sorted().toList()).orElse(List.of());
    }

    @Override
    public Optional<Region> find(RegionKey key) {
        Optional<RegionManager> manager = manager(key.world());
        if (manager.isEmpty()) {
            return Optional.empty();
        }
        ProtectedRegion region = manager.get().getRegion(key.id());
        if (region == null) {
            return key.global()
                    ? Optional.of(new Region(key, Region.Shape.NONE, null, null, List.of(), 0, null, People.NOBODY, People.NOBODY, Map.of(), false))
                    : Optional.empty();
        }
        boolean physical = region.isPhysicalArea();
        Region.Shape shape = !physical ? Region.Shape.NONE
                : region instanceof ProtectedPolygonalRegion ? Region.Shape.POLYGON : Region.Shape.CUBOID;
        return Optional.of(new Region(new RegionKey(key.world(), region.getId()), shape,
                physical ? point(region.getMinimumPoint()) : null, physical ? point(region.getMaximumPoint()) : null,
                shape != Region.Shape.POLYGON ? List.of()
                        : region.getPoints().stream().map(corner -> new Region.Corner(corner.x(), corner.z())).toList(),
                region.getPriority(), region.getParent() == null ? null : region.getParent().getId(),
                people(region.getOwners()), people(region.getMembers()), flags(region), region.isTransient()));
    }

    @Override
    public boolean exists(RegionKey key) {
        return manager(key.world()).filter(manager -> key.global() || manager.hasRegion(key.id())).isPresent();
    }

    // --- Flags -------------------------------------------------------------------

    @Override
    public List<FlagInfo> flags() {
        return WorldGuard.getInstance().getFlagRegistry().getAll().stream()
                .map(WorldGuardRegions::describe)
                .sorted(Comparator.comparing(FlagInfo::name))
                .toList();
    }

    @Override
    public Optional<FlagInfo> flag(String name) {
        return Optional.ofNullable(WorldGuard.getInstance().getFlagRegistry().get(name)).map(WorldGuardRegions::describe);
    }

    private static FlagInfo describe(Flag<?> flag) {
        List<String> choices = choices(flag);
        FlagInfo.Type type = switch (flag) {
            case UnknownFlag orphaned -> FlagInfo.Type.ORPHANED;
            case StateFlag state -> FlagInfo.Type.STATE;
            case BooleanFlag bool -> FlagInfo.Type.BOOLEAN;
            case EnumFlag<?> choice -> choices.isEmpty() ? FlagInfo.Type.TEXT : FlagInfo.Type.CHOICE;
            case RegistryFlag<?> choice -> choices.isEmpty() ? FlagInfo.Type.TEXT : FlagInfo.Type.CHOICE;
            case NumberFlag<?> number -> FlagInfo.Type.NUMBER;
            case StringFlag text -> FlagInfo.Type.TEXT;
            case SetFlag<?> set -> FlagInfo.Type.SET;
            case LocationFlag location -> FlagInfo.Type.LOCATION;
            case VectorFlag place -> FlagInfo.Type.LOCATION;
            default -> FlagInfo.Type.OTHER;
        };
        RegionGroupFlag group = flag.getRegionGroupFlag();
        return new FlagInfo(flag.getName(), type, choices, group == null || group.getDefault() == null ? null : lower(group.getDefault()));
    }

    static List<String> choices(Flag<?> flag) {
        Collection<String> values = switch (flag) {
            case StateFlag state -> List.of("allow", "deny");
            case BooleanFlag bool -> List.of("true", "false");
            case EnumFlag<?> choice -> java.util.Arrays.stream(choice.getEnumClass().getEnumConstants()).map(WorldGuardRegions::lower).toList();
            case RegistryFlag<?> choice -> choice.getRegistry().keySet().stream().sorted().toList();
            default -> List.of();
        };
        return values.size() > MOST_CHOICES ? List.of() : List.copyOf(values);
    }

    private static Map<String, FlagValue> flags(ProtectedRegion region) {
        Map<String, FlagValue> values = new TreeMap<>();
        for (Flag<?> flag : region.getFlags().keySet()) {
            // The group of a flag is saved as a flag of its own; here it is part of the value.
            if (!(flag instanceof RegionGroupFlag)) {
                value(region, flag).ifPresent(value -> values.put(flag.getName(), value));
            }
        }
        return values;
    }

    private static <T> Optional<FlagValue> value(ProtectedRegion region, Flag<T> flag) {
        T value = region.getFlag(flag);
        return value == null ? Optional.empty() : Optional.of(new FlagValue(text(flag, value), Decisions.group(region, flag)));
    }

    /** A value the way it can be typed again; one of the {@link #choices} if the flag has some. */
    @SuppressWarnings("unchecked")
    static <T> String text(Flag<T> flag, T value) {
        if (value instanceof Vector3 place) {
            return number(place.x()) + "," + number(place.y()) + "," + number(place.z());
        }
        if (flag instanceof MapFlag<?, ?> && value instanceof Map<?, ?> map) {
            MapFlag<Object, Object> entries = (MapFlag<Object, Object>) (Flag<?>) flag;
            return map.entrySet().stream().map(entry -> text(entries.getKeyFlag(), entry.getKey()) + "=" + text(entries.getValueFlag(), entry.getValue()))
                    .sorted().collect(Collectors.joining(","));
        }
        if (value instanceof Location location) {
            String place = number(location.getX()) + "," + number(location.getY()) + "," + number(location.getZ());
            return location.getYaw() == 0 && location.getPitch() == 0 ? place
                    : place + "," + number(location.getYaw()) + "," + number(location.getPitch());
        }
        if (value instanceof Enum<?> constant && flag instanceof EnumFlag<?>) {
            return lower(constant);
        }
        Object saved = flag.marshal(value);
        String text = saved instanceof Collection<?> several
                ? several.stream().map(String::valueOf).sorted().collect(Collectors.joining(", ")) : String.valueOf(saved);
        // As WorldGuard reads it: \n is a new line, and \\n are the two characters themselves.
        return text.replace("\\n", "\\\\n").replace("\n", "\\n");
    }

    private static String number(double value) {
        double rounded = Math.round(value * 100) / 100.0;
        return rounded == Math.rint(rounded) ? Long.toString((long) rounded) : Double.toString(rounded);
    }

    @Override
    public Change setFlag(RegionKey key, String name, String value, String group, UUID sender) throws InvalidFlagValueException {
        Flag<?> flag = WorldGuard.getInstance().getFlagRegistry().get(name);
        if (flag == null) {
            throw new InvalidFlagValueException("Unknown flag: " + name);
        }
        Player player = sender == null ? null : Bukkit.getPlayer(sender);
        Actor actor = player == null
                ? WorldGuardPlugin.inst().wrapCommandSender(Bukkit.getConsoleSender()) : WorldGuardPlugin.inst().wrapPlayer(player);
        return set(changing(key), flag, value, group, actor, player != null && player.getWorld().getName().equals(key.world()));
    }

    /** @param inThatWorld whether the sender is where the region is */
    static <T> Change set(ProtectedRegion region, Flag<T> flag, String value, String group, Actor sender, boolean inThatWorld)
            throws InvalidFlagValueException {
        Optional<FlagValue> before = value(region, flag);
        T parsed;
        if (value == null) {
            parsed = null;
        } else if (before.isPresent() && before.get().text().equals(value)) {
            // Only the group is another one. The text is not all of every value: places are rounded in it.
            parsed = region.getFlag(flag);
        } else if (flag instanceof LocationFlag && !inThatWorld) {
            throw InvalidFlagValueException.notInThatWorld();
        } else {
            try {
                parsed = flag.parseInput(FlagContext.create().setSender(sender).setInput(value).setObject("region", region).build());
            } catch (InvalidFlagFormat e) {
                throw new InvalidFlagValueException(e.getMessage());
            }
        }
        region.setFlag(flag, parsed);
        RegionGroupFlag groups = flag.getRegionGroupFlag();
        if (groups != null) {
            RegionGroup wanted = parsed == null || group == null ? null : RegionGroup.valueOf(group.toUpperCase(Locale.ROOT));
            // Like WorldGuard's own command: the usual group is not written down.
            region.setFlag(groups, wanted == groups.getDefault() ? null : wanted);
        }
        return new Change(before.map(FlagValue::toString).orElse(null), value(region, flag).map(FlagValue::toString).orElse(null));
    }

    // --- Who may do what ------------------------------------------------------------

    @Override
    public Situation at(UUID playerId, Place place, boolean isHere) {
        org.bukkit.World bukkitWorld = Bukkit.getWorld(place.world());
        if (bukkitWorld == null) {
            throw new IllegalArgumentException("World " + place.world() + " is not loaded");
        }
        World world = BukkitAdapter.adapt(bukkitWorld);
        Player online = isHere ? Bukkit.getPlayer(playerId) : null;
        OfflinePlayer absent = online != null ? null : absent(Bukkit.getOfflinePlayer(playerId));
        LocalPlayer player = online != null ? WorldGuardPlugin.inst().wrapPlayer(online) : WorldGuardPlugin.inst().wrapOfflinePlayer(absent);
        Boolean bypass = online == null ? null : platform().getSessionManager().hasBypass(player, world);

        RegionManager manager = container().get(world);
        RegionWorld.State state = state(world, manager);
        RegionQuery query = container().createQuery();
        Location location = new Location(world, place.x(), place.y(), place.z());
        ApplicableRegionSet here = query.getApplicableRegions(location);
        Decisions decisions = state == RegionWorld.State.ON
                ? new Decisions(here, manager.getRegion(RegionKey.GLOBAL), player) : null;
        List<Answer> answers = new ArrayList<>();
        for (Question question : Question.values()) {
            StateFlag[] flags = flags(question);
            boolean allowed = query.testBuild(location, player, flags);
            answers.add(switch (state) {
                case ON -> decisions.explain(question, allowed, flags);
                // The query would say no to building. Nobody asks it there: WorldGuard's listener leaves such a world alone.
                case OFF -> Answer.of(question, true, Answer.Basis.WORLD_OFF);
                case BROKEN -> Answer.of(question, allowed, Answer.Basis.WORLD_BROKEN);
            });
        }
        BlockVector3 block = location.toVector().toBlockPoint();
        // Whether WorldGuard knows the groups of somebody offline is up to the permissions plugin: with Vault it does,
        // with Bukkit's permissions alone it says that there are none.
        boolean noGroups = online == null && noGroups(() -> PermissionsResolverManager.getInstance().getGroups(absent));
        List<Situation.Here> regions = new ArrayList<>();
        boolean groupsUnknown = false;
        for (ProtectedRegion region : here) {
            Role role = Decisions.role(region, player);
            boolean unknown = noGroups && Decisions.moreByGroup(region, role);
            groupsUnknown |= unknown;
            regions.add(new Situation.Here(region.getId(), region.getPriority(), role, region.contains(block), unknown));
        }
        if (noGroups && state == RegionWorld.State.ON) {
            ProtectedRegion global = manager.getRegion(RegionKey.GLOBAL);
            groupsUnknown |= global != null && Decisions.moreByGroup(global, Decisions.role(global, player));
        }
        return new Situation(place, online != null, state, bypass, groupsUnknown, List.copyOf(regions), List.copyOf(answers));
    }

    /**
     * Whether somebody offline has no groups, or nobody can say which. Without a permissions plugin that has groups Vault
     * throws at that question. WorldGuard's own method for it would print the whole stack trace, for every single look.
     */
    boolean noGroups(Supplier<String[]> groups) {
        try {
            return groups.get().length == 0;
        } catch (RuntimeException | LinkageError e) {
            if (saidNoGroups.compareAndSet(false, true)) {
                logger.info("The permission groups of offline players are unknown on this server ("
                        + Objects.requireNonNullElse(e.getMessage(), e.toString()) + "). Where a region has groups, UniversalAdmin says so.");
            }
            return true;
        }
    }

    /**
     * Somebody the way Bukkit has them when they are not on the server. If they are, it hands out the player instead,
     * and with it WorldGuard would find their groups - which would give away that they are here.
     */
    static OfflinePlayer absent(OfflinePlayer player) {
        return (OfflinePlayer) Proxy.newProxyInstance(WorldGuardRegions.class.getClassLoader(), new Class<?>[] {OfflinePlayer.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getPlayer" -> null;
                    case "isOnline", "isConnected" -> false;
                    default -> {
                        try {
                            yield method.invoke(player, args);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                    }
                });
    }

    /** What WorldGuard's own listener asks for when a player does it. */
    private static StateFlag[] flags(Question question) {
        return switch (question) {
            case BREAK -> new StateFlag[] {Flags.BLOCK_BREAK};
            case PLACE -> new StateFlag[] {Flags.BLOCK_PLACE};
            case OPEN -> new StateFlag[] {Flags.CHEST_ACCESS};
            case USE -> new StateFlag[] {Flags.INTERACT, Flags.USE};
            case FIGHT -> new StateFlag[] {Flags.PVP};
        };
    }

    @Override
    public boolean contains(RegionKey key, int x, int y, int z) {
        return manager(key.world()).map(manager -> manager.getRegion(key.id())).filter(region -> region.contains(x, y, z)).isPresent();
    }

    @Override
    public Optional<Place> teleportFlag(RegionKey key) {
        return manager(key.world()).map(manager -> manager.getRegion(key.id())).map(region -> region.getFlag(Flags.TELE_LOC))
                .filter(location -> location.getExtent() instanceof World)
                .map(location -> new Place(((World) location.getExtent()).getName(), location.getX(), location.getY(), location.getZ()));
    }

    // --- Changes -----------------------------------------------------------------------

    @Override
    public Change setPriority(RegionKey key, int priority) {
        ProtectedRegion region = changing(key);
        int before = region.getPriority();
        region.setPriority(priority);
        return new Change(Integer.toString(before), Integer.toString(priority));
    }

    @Override
    public void add(RegionKey key, Role role, Person person) {
        DefaultDomain domain = domain(changing(key), role);
        switch (person) {
            case Person.Known known -> domain.addPlayer(known.id());
            case Person.Named named -> domain.addPlayer(named.name());
            case Person.Group group -> domain.addGroup(group.name());
        }
    }

    @Override
    public void remove(RegionKey key, Role role, Person person) {
        DefaultDomain domain = domain(changing(key), role);
        switch (person) {
            case Person.Known known -> domain.removePlayer(known.id());
            case Person.Named named -> domain.removePlayer(named.name());
            case Person.Group group -> domain.removeGroup(group.name());
        }
    }

    @Override
    public void delete(RegionKey key) {
        manager(key.world()).ifPresent(manager -> manager.removeRegion(key.id(), RemovalStrategy.UNSET_PARENT_IN_CHILDREN));
    }

    /** The region to change; {@code __global__} is made if it is not there yet, as WorldGuard's own commands do. */
    private static ProtectedRegion changing(RegionKey key) {
        RegionManager manager = manager(key.world()).orElseThrow(() -> new IllegalStateException("No regions in world " + key.world()));
        ProtectedRegion region = manager.getRegion(key.id());
        if (region == null && key.global()) {
            region = new GlobalProtectedRegion(RegionKey.GLOBAL);
            manager.addRegion(region);
        }
        if (region == null) {
            throw new IllegalStateException("No region " + key.id() + " in world " + key.world());
        }
        return region;
    }

    private static DefaultDomain domain(ProtectedRegion region, Role role) {
        return role == Role.OWNER ? region.getOwners() : region.getMembers();
    }

    private static People people(DefaultDomain domain) {
        return new People(Set.copyOf(domain.getUniqueIds()), Set.copyOf(domain.getPlayers()), Set.copyOf(domain.getGroups()));
    }

    private static Region.Point point(BlockVector3 point) {
        return new Region.Point(point.x(), point.y(), point.z());
    }

    private static String lower(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static Optional<RegionManager> manager(String world) {
        return Optional.ofNullable(Bukkit.getWorld(world)).map(loaded -> container().get(BukkitAdapter.adapt(loaded)));
    }

    private static RegionContainer container() {
        return platform().getRegionContainer();
    }

    private static WorldGuardPlatform platform() {
        return WorldGuard.getInstance().getPlatform();
    }
}
