package dev.universaladmin.worldguard.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.universaladmin.gui.GuiForm;
import dev.universaladmin.worldguard.action.SetFlagInput;
import dev.universaladmin.worldguard.region.FlagInfo;
import dev.universaladmin.worldguard.region.RegionKey;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FlagFormTest {

    private static final RegionKey SPAWN = new RegionKey("world", "spawn");
    private static final FlagInfo PVP = new FlagInfo("pvp", FlagInfo.Type.STATE, List.of("allow", "deny"), "all");
    private static final FlagInfo WITHOUT_GROUPS = new FlagInfo("greeting", FlagInfo.Type.TEXT, List.of(), null);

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
}
