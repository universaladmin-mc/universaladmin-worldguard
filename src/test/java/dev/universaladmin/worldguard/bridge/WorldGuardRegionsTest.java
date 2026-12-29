package dev.universaladmin.worldguard.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sk89q.worldguard.protection.flags.BooleanFlag;
import com.sk89q.worldguard.protection.flags.EnumFlag;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.IntegerFlag;
import com.sk89q.worldguard.protection.flags.SetFlag;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.StringFlag;
import java.util.List;
import java.util.Set;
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
}
