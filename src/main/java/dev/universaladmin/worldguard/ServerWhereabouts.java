package dev.universaladmin.worldguard;

import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.core.UniversalAdminProvider;
import dev.universaladmin.status.Nicks;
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
    public Optional<Place> now(PlayerRef player, CommandSender viewer) {
        return Optional.ofNullable(Bukkit.getPlayer(player.id())).filter(online -> mayKnow(viewer, online, player, nick(player.id())))
                .map(Player::getLocation).map(ServerWhereabouts::place);
    }

    /**
     * Vanished staff are only here for those who can see them. Somebody with a nick is not here under their own name for
     * those who only see the nick: they would know who it is. The console sees everybody.
     *
     * @param asked how {@code viewer} calls {@code player}
     */
    static boolean mayKnow(CommandSender viewer, Player player, PlayerRef asked, Optional<Nicks.Nick> nick) {
        if (!(viewer instanceof Player self) || self.equals(player)) {
            return true;
        }
        boolean behindNick = nick.filter(worn -> worn.realName().equalsIgnoreCase(asked.name())
                && !worn.name().equalsIgnoreCase(asked.name())).isPresent();
        return self.canSee(player) && (!behindNick || self.hasPermission(Nicks.SEE_REAL_NAME.value()));
    }

    private static Optional<Nicks.Nick> nick(UUID player) {
        return UniversalAdminProvider.find().flatMap(platform -> platform.services().get(Nicks.class)).flatMap(nicks -> nicks.nick(player));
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
