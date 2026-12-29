package dev.universaladmin.worldguard.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.core.UniversalAdmin;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Role;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class PagesTest {

    /** UniversalAdmin 2.5 and newer asks this again at every click and update of a page that is open. */
    @Test
    void areForThoseWhoMaySeeRegions() {
        UniversalAdmin platform = (UniversalAdmin) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {UniversalAdmin.class},
                (proxy, method, args) -> null);
        RegionGui gui = new RegionGui(platform, null, null, null, null, null);
        RegionKey spawn = new RegionKey("world", "spawn");
        PlayerRef alex = new PlayerRef(UUID.randomUUID(), "Alex");

        List<Predicate<Player>> pages = List.of(new WorldListPage(gui)::mayOpen, new RegionListPage(gui, RegionListPage.Scope.of(alex))::mayOpen,
                new RegionPage(gui, spawn)::mayOpen, new PeoplePage(gui, spawn, Role.OWNER)::mayOpen, new FlagListPage(gui, spawn, "")::mayOpen,
                new PlayerRegionsPage(gui, alex)::mayOpen);

        for (Predicate<Player> mayOpen : pages) {
            assertTrue(mayOpen.test(viewer("universaladmin.worldguard.view")));
            assertFalse(mayOpen.test(viewer("universaladmin.players.view")));
        }
    }

    private static Player viewer(String permission) {
        return (Player) Proxy.newProxyInstance(PagesTest.class.getClassLoader(), new Class<?>[] {Player.class},
                (proxy, method, args) -> method.getName().equals("hasPermission") && permission.equals(args[0]));
    }
}
