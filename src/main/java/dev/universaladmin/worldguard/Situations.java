package dev.universaladmin.worldguard;

import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.scheduler.TaskScheduler;
import dev.universaladmin.worldguard.region.Place;
import dev.universaladmin.worldguard.region.Regions;
import dev.universaladmin.worldguard.region.Situation;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.command.CommandSender;

/**
 * Asks WorldGuard about a player where they are, or where they were when they left. Whoever may not know that they are
 * here - vanished staff, or the name behind a nick - gets the answer for somebody who is not on the server, in the same
 * words.
 */
public final class Situations {

    /** Where players are. */
    public interface Whereabouts {

        /** Where somebody is right now; empty if they are not on this server or {@code viewer} must not know that they are. */
        Optional<Place> now(PlayerRef player, CommandSender viewer);

        /**
         * Where somebody was when they left this server the last time - also if they are back by now. Empty if nobody
         * knows. Can read their file.
         */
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

    /** At once for somebody who is on this server, as far as {@code viewer} knows; empty for anybody else. Main thread. */
    public Optional<Situation> now(PlayerRef player, CommandSender viewer) {
        return whereabouts.now(player, viewer).map(place -> regions.at(player.id(), place, true));
    }

    /**
     * Also for somebody who is not here: at the place where they left. Empty if there is none, or if its world is not
     * loaded any more. Reading that, and an offline player's groups, can take the disk - off the main thread.
     */
    public CompletableFuture<Optional<Situation>> of(PlayerRef player, CommandSender viewer) {
        Optional<Situation> now = now(player, viewer);
        if (now.isPresent()) {
            return CompletableFuture.completedFuture(now);
        }
        return scheduler.supplyAsync(() -> whereabouts.last(player.id())
                .filter(place -> regions.world(place.world()).isPresent())
                .map(place -> regions.at(player.id(), place, false)));
    }
}
