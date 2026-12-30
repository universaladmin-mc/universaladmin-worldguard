package dev.universaladmin.worldguard.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.Vector3;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.internal.platform.WorldGuardPlatform;
import com.sk89q.worldguard.protection.flags.BooleanFlag;
import com.sk89q.worldguard.protection.flags.EnumFlag;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.FlagContext;
import com.sk89q.worldguard.protection.flags.IntegerFlag;
import com.sk89q.worldguard.protection.flags.InvalidFlagFormat;
import com.sk89q.worldguard.protection.flags.MapFlag;
import com.sk89q.worldguard.protection.flags.RegionGroup;
import com.sk89q.worldguard.protection.flags.SetFlag;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.StringFlag;
import com.sk89q.worldguard.protection.flags.VectorFlag;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import dev.universaladmin.worldguard.region.Change;
import dev.universaladmin.worldguard.region.InvalidFlagValueException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permissible;
import org.junit.jupiter.api.Test;

class WorldGuardRegionsTest {

    /** As other plugins register it. */
    enum Speed {
        SLOW, VERY_FAST
    }

    private static <T> void isAChoice(Flag<T> flag, T value) {
        String text = WorldGuardRegions.text(flag, value);
        assertTrue(WorldGuardRegions.choices(flag).contains(text), flag.getName() + ": " + text);
    }

    @Test
    void aValueIsOneOfTheChoicesSoTheFormCanPreselectIt() {
        isAChoice(new StateFlag("state", false), StateFlag.State.DENY);
        isAChoice(new BooleanFlag("bool"), true);
        isAChoice(new EnumFlag<>("speed", Speed.class), Speed.VERY_FAST);
    }

    @Test
    void otherValuesCanBeTypedAgain() {
        assertEquals("-3", WorldGuardRegions.text(new IntegerFlag("number"), -3));
        assertEquals("one\\ntwo", WorldGuardRegions.text(new StringFlag("text"), "one\ntwo"));
        assertEquals("/home, /spawn", WorldGuardRegions.text(new SetFlag<>("commands", new StringFlag(null)), Set.of("/spawn", "/home")));
        assertEquals(List.of(), WorldGuardRegions.choices(new StringFlag("text")));
    }

    private static <T> T typed(Flag<T> flag, String text) throws InvalidFlagFormat {
        return flag.parseInput(FlagContext.create().setInput(text).build());
    }

    private static <T> void comesBack(Flag<T> flag, T value, String text) throws InvalidFlagFormat {
        assertEquals(text, WorldGuardRegions.text(flag, value));
        assertEquals(value, typed(flag, text));
    }

    /** What the form shows is what WorldGuard reads again. */
    @Test
    void whatIsShownIsReadAsTheSameValue() throws InvalidFlagFormat {
        // It tells its platform about everything that it reads.
        WorldGuard.getInstance().setPlatform((WorldGuardPlatform) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {WorldGuardPlatform.class}, (proxy, method, args) -> null));
        comesBack(new MapFlag<>("limits", new StringFlag(null), new IntegerFlag(null)), Map.of("stone", 3, "dirt", 1), "dirt=1,stone=3");
        comesBack(new MapFlag<>("speeds", new StringFlag(null), new EnumFlag<>(null, Speed.class)), Map.of("boat", Speed.VERY_FAST), "boat=very_fast");
        comesBack(new VectorFlag("middle"), Vector3.at(1, -2.5, 3), "1,-2.5,3");
        comesBack(new StringFlag("text"), "one\ntwo", "one\\ntwo");
        comesBack(new StringFlag("text"), "not a new line: \\n", "not a new line: \\\\n");
    }

    @Test
    void anotherGroupLeavesTheValueExactlyAsItIs() throws InvalidFlagValueException {
        VectorFlag flag = new VectorFlag("middle");
        ProtectedRegion region = new ProtectedCuboidRegion("spawn", BlockVector3.ZERO, BlockVector3.ONE);
        region.setFlag(flag, Vector3.at(1.23456, 64, 2));

        assertEquals(new Change("1.23,64,2", "1.23,64,2 (members)"), WorldGuardRegions.set(region, flag, "1.23,64,2", "members", null, true));
        assertEquals(Vector3.at(1.23456, 64, 2), region.getFlag(flag));
        assertEquals(RegionGroup.MEMBERS, region.getFlag(flag.getRegionGroupFlag()));
    }

    /** Otherwise WorldGuard would find the groups of somebody vanished, and none for somebody who is really away. */
    @Test
    void somebodyAbsentIsNobodysPlayer() {
        UUID id = UUID.randomUUID();
        OfflinePlayer online = (OfflinePlayer) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {Player.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getUniqueId" -> id;
            case "getPlayer" -> proxy;
            case "isOnline" -> true;
            default -> throw new UnsupportedOperationException(method.getName());
        });

        OfflinePlayer absent = WorldGuardRegions.absent(online);

        assertEquals(id, absent.getUniqueId());
        assertNull(absent.getPlayer());
        assertFalse(absent.isOnline());
        assertFalse(absent instanceof Permissible);
    }

    /** As with Vault, but no permissions plugin that has groups. */
    @Test
    void groupsNobodyCanTellAreSaidOnce() {
        List<String> said = new ArrayList<>();
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {

            @Override
            public void publish(LogRecord line) {
                assertNull(line.getThrown());
                said.add(line.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        WorldGuardRegions regions = new WorldGuardRegions(logger);

        assertTrue(regions.noGroups(() -> new String[0]));
        assertFalse(regions.noGroups(() -> new String[] {"vip"}));
        assertEquals(List.of(), said);
        for (int look = 0; look < 3; look++) {
            assertTrue(regions.noGroups(() -> {
                throw new UnsupportedOperationException("SuperPerms no group permissions.");
            }));
        }
        assertEquals(1, said.size());
        assertTrue(said.getFirst().contains("SuperPerms no group permissions.") && !said.getFirst().contains("\n"), said.getFirst());
    }
}
