package dev.universaladmin.worldguard.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.universaladmin.gui.GuiForm;
import dev.universaladmin.worldguard.action.SetFlagInput;
import dev.universaladmin.worldguard.region.FlagInfo;
import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.People;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FlagFormTest {

    private static final Region SPAWN = spawn(Map.of());
    private static final FlagInfo PVP = new FlagInfo("pvp", FlagInfo.Type.STATE, List.of("allow", "deny"), "all");
    private static final FlagInfo WITHOUT_GROUPS = new FlagInfo("greeting", FlagInfo.Type.TEXT, List.of(), null);
    private static final FlagInfo MESSAGE = new FlagInfo("deny-message", FlagInfo.Type.TEXT, List.of(), "all");

    private static Region spawn(Map<String, FlagValue> flags) {
        return new Region(new RegionKey("world", "spawn"), Region.Shape.NONE, null, null, List.of(), 0, null, People.NOBODY, People.NOBODY, flags, false);
    }

    @Test
    void theUsualGroupIsNotWrittenDown() {
        assertEquals(new SetFlagInput(SPAWN, "pvp", "deny", null), FlagForm.input(SPAWN, PVP, GuiForm.Response.of(Map.of("value", "deny", "group", "all"))));
        assertEquals(new SetFlagInput(SPAWN, "pvp", "deny", "non_members"),
                FlagForm.input(SPAWN, PVP, GuiForm.Response.of(Map.of("value", "deny", "group", "non_members"))));
    }

    @Test
    void nothingTakesTheFlagOff() {
        assertEquals(new SetFlagInput(SPAWN, "pvp", null, null),
                FlagForm.input(SPAWN, PVP, GuiForm.Response.of(Map.of("value", FlagForm.NOT_SET, "group", "all"))));
        assertEquals(new SetFlagInput(SPAWN, "greeting", null, null), FlagForm.input(SPAWN, WITHOUT_GROUPS, GuiForm.Response.of(Map.of("value", "  "))));
    }

    /** What the form showed comes back as it was, so nothing is changed - whatever the value looks like. */
    @Test
    void confirmingWithoutAChangeChangesNothing() {
        for (FlagValue value : List.of(new FlagValue("", null), new FlagValue(" two spaces ", null), new FlagValue("Hi", "members"))) {
            SetFlagInput input = FlagForm.input(spawn(Map.of("deny-message", value)), MESSAGE,
                    GuiForm.Response.of(Map.of("value", value.text(), "group", value.group() == null ? "all" : value.group())));

            assertEquals(value, input.after());
            assertEquals(input.before(), input.after());
        }
    }

    @Test
    void anEmptyValueCanGetAnotherGroupOrBeTakenOff() {
        Region mute = spawn(Map.of("deny-message", new FlagValue("", null)));

        assertEquals(new FlagValue("", "non_members"), FlagForm.input(mute, MESSAGE, GuiForm.Response.of(Map.of("value", "", "group", "non_members"))).after());
        assertNull(FlagForm.input(mute, MESSAGE, GuiForm.Response.of(Map.of("value", "", "group", "all", "remove", true))).after());
    }
}
