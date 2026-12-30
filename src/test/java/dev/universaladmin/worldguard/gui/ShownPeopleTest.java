package dev.universaladmin.worldguard.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.core.ServiceRegistry;
import dev.universaladmin.core.UniversalAdmin;
import dev.universaladmin.status.Nicks;
import dev.universaladmin.worldguard.FakeRegions;
import dev.universaladmin.worldguard.PlayerLookup;
import dev.universaladmin.worldguard.RegionTexts;
import dev.universaladmin.worldguard.TestMessages;
import dev.universaladmin.worldguard.TestScheduler;
import dev.universaladmin.worldguard.region.Person;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Role;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

/** Owners and members with a nick: named to those who may look behind it, and only counted for everybody else. */
class ShownPeopleTest {

    private final FakeRegions regions = new FakeRegions(new TestScheduler());
    private final RegionKey office = regions.region("world", "office", 0, null);
    private final Map<UUID, String> names = new HashMap<>();
    private final List<Nicks.Nick> nicks = new ArrayList<>();
    private final Player helper = viewer(false);
    private final Player admin = viewer(true);

    private static Player viewer(boolean seesNames) {
        UUID id = UUID.randomUUID();
        return (Player) Proxy.newProxyInstance(ShownPeopleTest.class.getClassLoader(), new Class<?>[] {Player.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getUniqueId" -> id;
            case "hasPermission" -> seesNames && args[0].equals("universaladmin.nick.see");
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private UUID owner(String name) {
        return owner(UUID.randomUUID(), name);
    }

    private UUID owner(UUID id, String name) {
        names.put(id, name);
        regions.add(office, Role.OWNER, new Person.Known(id));
        return id;
    }

    private void nick(UUID player, String nick) {
        nicks.add(new Nicks.Nick(player, nick, names.get(player), null, null));
    }

    private RegionGui gui(String locale) {
        ServiceRegistry services = new ServiceRegistry();
        services.register(Nicks.class, new Nicks() {

            @Override
            public Optional<Nick> nick(UUID player) {
                return nicks.stream().filter(nick -> nick.playerId().equals(player)).findFirst();
            }

            @Override
            public Optional<Nick> byName(String name) {
                return nicks.stream().filter(nick -> nick.name().equalsIgnoreCase(name)).findFirst();
            }

            @Override
            public List<Nick> active() {
                return nicks;
            }
        });
        TestMessages messages = new TestMessages(locale);
        UniversalAdmin platform = (UniversalAdmin) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {UniversalAdmin.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "services" -> services;
                    case "messages" -> messages;
                    default -> null;
                });
        return new RegionGui(platform, regions, null, null, new PlayerLookup() {

            @Override
            public CompletableFuture<Map<UUID, String>> names(Collection<UUID> ids) {
                return CompletableFuture.completedFuture(ids.stream().collect(Collectors.toMap(id -> id, names::get)));
            }

            @Override
            public CompletableFuture<Optional<PlayerRef>> find(String name) {
                throw new UnsupportedOperationException();
            }
        }, new RegionTexts(messages));
    }

    /** What the owners' button of the region page says below its name. */
    private String button(Player viewer, String locale) {
        RegionGui gui = gui(locale);
        Region region = regions.find(office).orElseThrow();
        return new RegionPage(gui, office).names(gui.shown(region.owners(), viewer), names).stream()
                .map(PlainTextComponentSerializer.plainText()::serialize).collect(Collectors.joining(" | "));
    }

    private List<PeoplePage.Entry> list(Player viewer) {
        return new PeoplePage(gui("en_US"), office, Role.OWNER).load(viewer).join();
    }

    private PeoplePage.Entry somebody(UUID player) {
        return new PeoplePage.Entry.Somebody(regions.find(office).orElseThrow(), new Person.Known(player), names.get(player));
    }

    @Test
    void whoeverWearsANickIsOnlyCounted() {
        UUID boss = owner("Boss");
        UUID alex = owner("Alex");
        nick(boss, "Falke");

        assertEquals("- Alex | - someone who wears a nick", button(helper, "en_US"));
        assertEquals("- Alex | - jemand mit einem Nick", button(helper, "de_DE"));
        assertEquals(List.of(somebody(alex), new PeoplePage.Entry.BehindNicks(1)), list(helper));

        nick(alex, "Rabe");
        assertEquals("- 2 players who wear a nick", button(helper, "en_US"));
        assertEquals("- 2 Spieler mit einem Nick", button(helper, "de_DE"));
        assertEquals(List.of(new PeoplePage.Entry.BehindNicks(2)), list(helper), "nobody here that could be removed");
    }

    @Test
    void whoMayLookBehindNicksReadsEverybody() {
        UUID boss = owner("Boss");
        UUID alex = owner("Alex");
        nick(boss, "Falke");

        assertEquals("- Alex | - Boss", button(admin, "en_US"));
        assertEquals(List.of(somebody(alex), somebody(boss)), list(admin));
    }

    @Test
    void withoutANickNothingIsHidden() {
        UUID boss = owner("Boss");
        UUID alex = owner("Alex");
        nick(boss, "boss");
        nick(owner(helper.getUniqueId(), "Helper"), "Rabe");

        assertEquals("- Alex | - Boss | - Helper", button(helper, "en_US"), "their own name, and a nick that only writes it another way");
        assertEquals(List.of(somebody(alex), somebody(boss), somebody(helper.getUniqueId())), list(helper));
    }

    /** From the time when WorldGuard saved names. */
    @Test
    void anOldEntryByNameIsHiddenToo() {
        UUID boss = UUID.randomUUID();
        names.put(boss, "Boss");
        regions.add(office, Role.OWNER, new Person.Named("boss"));
        regions.add(office, Role.OWNER, new Person.Group("staff"));
        nick(boss, "Falke");

        assertEquals("- g:staff | - someone who wears a nick", button(helper, "en_US"));
        assertEquals("- g:staff | - boss", button(admin, "en_US"));
    }

    @Test
    void theRestIsCountedWithoutThem() {
        for (int i = 1; i <= 8; i++) {
            owner("Player" + i);
        }
        nick(owner("Boss"), "Falke");

        assertEquals("- Player1 | - Player2 | - Player3 | - Player4 | - Player5 | - Player6 | - someone who wears a nick | and 2 more",
                button(helper, "en_US"));
        assertEquals("- Boss | - Player1 | - Player2 | - Player3 | - Player4 | - Player5 | and 3 more", button(admin, "en_US"));
    }
}
