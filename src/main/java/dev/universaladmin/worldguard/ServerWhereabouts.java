package dev.universaladmin.worldguard;

import dev.universaladmin.worldguard.region.Place;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Where players are on this server, and where they left it. */
final class ServerWhereabouts implements Situations.Whereabouts, Listener {

    /**
     * For everybody who is here: where they had left before they came. Read while they log in - from then on their file
     * says where they are, because the server saves it every few minutes.
     */
    private final Map<UUID, Place> left = new ConcurrentHashMap<>();

    @Override
    public Optional<Place> now(UUID player, CommandSender viewer) {
        return Optional.ofNullable(Bukkit.getPlayer(player)).filter(online -> mayKnow(viewer, online)).map(Player::getLocation).map(ServerWhereabouts::place);
    }

    /** Vanished staff are only here for those who can see them; the console sees everybody. */
    static boolean mayKnow(CommandSender viewer, Player player) {
        return !(viewer instanceof Player self) || self.equals(player) || self.canSee(player);
    }

    @Override
    public Optional<Place> last(UUID id) {
        OfflinePlayer player = Bukkit.getOfflinePlayer(id);
        // Of somebody who is here it would be the place where they are.
        return player instanceof Player ? Optional.ofNullable(left.get(id))
                : Optional.ofNullable(player.getLocation()).filter(Location::isWorldLoaded).map(ServerWhereabouts::place);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            last(event.getUniqueId()).ifPresent(place -> left.put(event.getUniqueId(), place));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        left.remove(event.getPlayer().getUniqueId());
    }

    private static Place place(Location location) {
        return new Place(location.getWorld().getName(), location.getX(), location.getY(), location.getZ());
    }
}
