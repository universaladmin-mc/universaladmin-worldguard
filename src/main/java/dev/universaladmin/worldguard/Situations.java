package dev.universaladmin.worldguard;

import dev.universaladmin.scheduler.TaskScheduler;
import dev.universaladmin.worldguard.region.Place;
import dev.universaladmin.worldguard.region.Regions;
import dev.universaladmin.worldguard.region.Situation;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Asks WorldGuard about a player where they are, or where they were when they left. */
public final class Situations {

    /** Where players are. */
    public interface Whereabouts {

        /** Where somebody who is on this server is right now. */
        Optional<Place> now(UUID player);

        /** Where somebody was when they left this server. Reads their file. */
        Optional<Place> last(UUID player);
    }

    private final Regions regions;
    private final TaskScheduler scheduler;
    private final Whereabouts whereabouts;

    public Situations(Regions regions, TaskScheduler scheduler, Whereabouts whereabouts) {
        this.regions = regions;
        this.scheduler = scheduler;
        this.whereabouts = whereabouts;
    }

    /** At once for somebody who is on this server; empty for anybody else. Main thread. */
    public Optional<Situation> now(UUID player) {
        return whereabouts.now(player).map(place -> regions.at(player, place));
    }

    /**
     * Also for somebody who is not here: at the place where they left. Empty if there is none, or if its world is not
     * loaded any more. Reading that, and an offline player's groups, can take the disk - off the main thread.
     */
    public CompletableFuture<Optional<Situation>> of(UUID player) {
        Optional<Situation> now = now(player);
        if (now.isPresent()) {
            return CompletableFuture.completedFuture(now);
        }
        return scheduler.supplyAsync(() -> whereabouts.last(player)
                .filter(place -> regions.world(place.world()).isPresent())
                .map(place -> regions.at(player, place)));
    }

    static Whereabouts server() {
        return new Whereabouts() {

            @Override
            public Optional<Place> now(UUID player) {
                return Optional.ofNullable(Bukkit.getPlayer(player)).map(Player::getLocation).map(Situations::place);
            }

            @Override
            public Optional<Place> last(UUID player) {
                return Optional.ofNullable(Bukkit.getOfflinePlayer(player).getLocation())
                        .filter(Location::isWorldLoaded).map(Situations::place);
            }
        };
    }

    private static Place place(Location location) {
        return new Place(location.getWorld().getName(), location.getX(), location.getY(), location.getZ());
    }
}
