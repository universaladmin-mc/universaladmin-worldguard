package dev.universaladmin.worldguard.action;

import dev.universaladmin.action.Action;
import dev.universaladmin.action.ActionContext;
import dev.universaladmin.action.ActionId;
import dev.universaladmin.action.ActionResult;
import dev.universaladmin.action.ActionResult.FailureReason;
import dev.universaladmin.localization.MessageKey;
import dev.universaladmin.scheduler.TaskScheduler;
import dev.universaladmin.worldguard.region.Place;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.Region.Point;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Regions;
import dev.universaladmin.worldguard.region.SafeSpot;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * Takes the staff member into a region: to the place of its {@code teleport} flag, otherwise to the first place in it
 * where somebody can stand - see {@link SafeSpot}.
 */
public final class TeleportAction implements Action<RegionKey, Place> {

    private static final Set<Material> HURTS = Set.of(Material.LAVA, Material.FIRE, Material.SOUL_FIRE, Material.MAGMA_BLOCK,
            Material.CACTUS, Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.SWEET_BERRY_BUSH, Material.WITHER_ROSE,
            Material.POWDER_SNOW, Material.COBWEB, Material.NETHER_PORTAL, Material.END_PORTAL, Material.POINTED_DRIPSTONE);

    private final Regions regions;
    private final TaskScheduler scheduler;

    public TeleportAction(Regions regions, TaskScheduler scheduler) {
        this.regions = regions;
        this.scheduler = scheduler;
    }

    @Override
    public ActionId id() {
        return RegionActionIds.TELEPORT;
    }

    @Override
    public CompletableFuture<ActionResult<Place>> execute(ActionContext context, RegionKey key) {
        return scheduler.supplyOnMainThread(() -> start(context, key)).thenCompose(future -> future);
    }

    private CompletableFuture<ActionResult<Place>> start(ActionContext context, RegionKey key) {
        Player player = context.actor().playerId() == null ? null : Bukkit.getPlayer(context.actor().playerId());
        if (player == null) {
            return failed(FailureReason.VALIDATION, "command.error.player-only");
        }
        Optional<Region> region = regions.find(key);
        World world = Bukkit.getWorld(key.world());
        if (region.isEmpty() || world == null) {
            return CompletableFuture.completedFuture(RegionActions.gone(key));
        }
        Optional<Location> flag = regions.teleportFlag(key).flatMap(TeleportAction::location);
        if (flag.isPresent()) {
            return flag.get().getWorld().getChunkAtAsync(flag.get()).thenCompose(chunk -> onMainThread(() -> {
                Block feet = flag.get().getBlock();
                return HURTS.contains(feet.getType()) || HURTS.contains(feet.getRelative(0, 1, 0).getType())
                        ? search(player, region.get(), world) : teleport(player, key, flag.get());
            }));
        }
        return search(player, region.get(), world);
    }

    private CompletableFuture<ActionResult<Place>> search(Player player, Region region, World world) {
        if (region.shape() == Region.Shape.NONE) {
            return failed(FailureReason.CONFLICT, "worldguard.error.no-place", region.key().id());
        }
        return search(player, region, world, SafeSpot.columns(region.min(), region.max()), 0);
    }

    /** One column after the other: the next one only once this one's chunk is there and nobody can stand in it. */
    private CompletableFuture<ActionResult<Place>> search(Player player, Region region, World world, List<Point> columns, int next) {
        if (next >= columns.size()) {
            return failed(FailureReason.NOT_FOUND, "worldguard.error.no-safe-spot", region.key().id());
        }
        Point column = columns.get(next);
        return world.getChunkAtAsync(column.x() >> 4, column.z() >> 4).thenCompose(chunk -> onMainThread(() -> {
            int bottom = Math.max(region.min().y(), world.getMinHeight() + 1);
            // Below the ceiling of the Nether, not on it.
            int top = Math.min(region.max().y(), world.getMinHeight() + world.getLogicalHeight() - 2);
            return SafeSpot.in(column, bottom, top, new WorldBlocks(world), (x, y, z) -> regions.contains(region.key(), x, y, z))
                    .map(spot -> teleport(player, region.key(), new Location(world, spot.x() + 0.5, spot.y(), spot.z() + 0.5,
                            player.getLocation().getYaw(), player.getLocation().getPitch())))
                    .orElseGet(() -> search(player, region, world, columns, next + 1));
        }));
    }

    private CompletableFuture<ActionResult<Place>> teleport(Player player, RegionKey region, Location to) {
        if (!player.isOnline()) {
            return failed(FailureReason.CONFLICT, "command.error.player-not-online", player.getName());
        }
        // Paper refuses to teleport a player somebody is riding on.
        player.eject();
        Place place = new Place(to.getWorld().getName(), to.getX(), to.getY(), to.getZ());
        return player.teleportAsync(to).thenApply(done -> Boolean.TRUE.equals(done)
                ? ActionResult.success(place, MessageKey.of("worldguard.result.teleported"), region.id(), place.block())
                : ActionResult.failure(FailureReason.CONFLICT, MessageKey.of("worldguard.error.teleport-refused")));
    }

    private <R> CompletableFuture<R> onMainThread(Supplier<CompletableFuture<R>> step) {
        return scheduler.supplyOnMainThread(step).thenCompose(future -> future);
    }

    private static Optional<Location> location(Place place) {
        return Optional.ofNullable(Bukkit.getWorld(place.world())).map(world -> new Location(world, place.x(), place.y(), place.z()));
    }

    private static CompletableFuture<ActionResult<Place>> failed(FailureReason reason, String key, Object... args) {
        return CompletableFuture.completedFuture(ActionResult.failure(reason, MessageKey.of(key), args));
    }

    private record WorldBlocks(World world) implements SafeSpot.Blocks {

        @Override
        public boolean carries(int x, int y, int z) {
            Block block = world.getBlockAt(x, y, z);
            Material type = block.getType();
            // Fences and walls are higher than a block: whoever is put on top is stuck in them.
            return type.isSolid() && !block.isPassable() && !HURTS.contains(type)
                    && !Tag.FENCES.isTagged(type) && !Tag.WALLS.isTagged(type) && !Tag.FENCE_GATES.isTagged(type);
        }

        @Override
        public boolean free(int x, int y, int z) {
            Block block = world.getBlockAt(x, y, z);
            return block.isPassable() && !block.isLiquid() && !HURTS.contains(block.getType());
        }
    }
}
