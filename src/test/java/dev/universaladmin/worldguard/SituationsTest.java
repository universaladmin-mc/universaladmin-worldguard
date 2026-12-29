package dev.universaladmin.worldguard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.status.Nicks;
import dev.universaladmin.worldguard.region.Place;
import dev.universaladmin.worldguard.region.Situation;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

/** Vanished staff, and whoever is called by the name behind their nick, must look like somebody who is not on the server, down to the last word. */
class SituationsTest {

    private static final Place OFFICE = new Place("world", 500, 64, 500);
    private static final Place WHERE_THEY_LEFT = new Place("world", 1, 64, 1);

    private final TestScheduler scheduler = new TestScheduler();
    private final FakeRegions regions = new FakeRegions(scheduler);
    private final Map<UUID, Place> left = new HashMap<>();
    private final Player boss = player(false, false);
    private final Player helper = player(false, false);
    private final Player admin = player(true, true);
    private final PlayerRef asBoss = new PlayerRef(boss.getUniqueId(), "Boss");
    private final PlayerRef asFalke = new PlayerRef(boss.getUniqueId(), "Falke");
    private Nicks.Nick nick;
    private final Situations situations = new Situations(regions, scheduler, new Situations.Whereabouts() {

        @Override
        public Optional<Place> now(PlayerRef player, CommandSender viewer) {
            return Optional.of(boss).filter(online -> online.getUniqueId().equals(player.id())
                    && ServerWhereabouts.mayKnow(viewer, online, player, Optional.ofNullable(nick))).map(online -> OFFICE);
        }

        @Override
        public Optional<Place> last(UUID player) {
            return Optional.ofNullable(left.get(player));
        }
    });

    /**
     * @param seesAll whether they see vanished players
     * @param seesNames whether they may look behind nicks
     */
    private static Player player(boolean seesAll, boolean seesNames) {
        UUID id = UUID.randomUUID();
        return (Player) Proxy.newProxyInstance(SituationsTest.class.getClassLoader(), new Class<?>[] {Player.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getUniqueId" -> id;
            case "canSee" -> seesAll;
            case "hasPermission" -> seesNames && args[0].equals("universaladmin.nick.see");
            case "equals" -> proxy == args[0];
            case "hashCode" -> id.hashCode();
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private Optional<Situation> of(PlayerRef player, CommandSender viewer) {
        return situations.of(player, viewer).join();
    }

    @Test
    void whoMaySeeThemGetsWhereTheyAreNow() {
        left.put(boss.getUniqueId(), WHERE_THEY_LEFT);
        CommandSender console = (CommandSender) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {ConsoleCommandSender.class}, (proxy, method, args) -> null);

        for (CommandSender viewer : new CommandSender[] {admin, console, boss}) {
            Situation situation = of(asBoss, viewer).orElseThrow();
            assertEquals(OFFICE, situation.place());
            assertTrue(situation.here());
            assertEquals(Optional.of(situation), situations.now(asBoss, viewer));
        }
    }

    @Test
    void everybodyElseGetsWhatTheyGetForSomebodyWhoIsNotHere() {
        PlayerRef offline = new PlayerRef(UUID.randomUUID(), "Offline");
        left.put(boss.getUniqueId(), WHERE_THEY_LEFT);
        left.put(offline.id(), WHERE_THEY_LEFT);

        Situation hidden = of(asBoss, helper).orElseThrow();
        assertFalse(hidden.here());
        assertEquals(of(offline, helper).orElseThrow(), hidden);
        assertEquals(Optional.empty(), situations.now(asBoss, helper));
    }

    @Test
    void aPlaceNobodyKnowsIsNotReplacedByTheOneWhereTheyAre() {
        assertEquals(Optional.empty(), of(asBoss, helper));
    }

    @Test
    void nobodyIsHereByTheNameBehindTheirNickForThoseWhoOnlySeeTheNick() {
        Player seesPlayersOnly = player(true, false);
        nick = new Nicks.Nick(boss.getUniqueId(), "Falke", "Boss", null, null);
        left.put(boss.getUniqueId(), WHERE_THEY_LEFT);

        assertEquals(WHERE_THEY_LEFT, of(asBoss, seesPlayersOnly).orElseThrow().place());
        assertFalse(of(asBoss, seesPlayersOnly).orElseThrow().here());
        assertEquals(Optional.empty(), situations.now(asBoss, seesPlayersOnly));

        assertEquals(OFFICE, of(asFalke, seesPlayersOnly).orElseThrow().place());
        assertEquals(OFFICE, of(asBoss, admin).orElseThrow().place());
        assertEquals(OFFICE, of(asBoss, boss).orElseThrow().place());
    }
}
