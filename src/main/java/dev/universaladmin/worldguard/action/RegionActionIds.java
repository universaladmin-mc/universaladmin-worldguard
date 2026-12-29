package dev.universaladmin.worldguard.action;

import dev.universaladmin.action.ActionId;
import java.util.List;

public final class RegionActionIds {

    public static final ActionId SET_FLAG = ActionId.of("worldguard", "set-flag");
    public static final ActionId SET_PRIORITY = ActionId.of("worldguard", "set-priority");
    public static final ActionId ADD_PERSON = ActionId.of("worldguard", "add-person");
    public static final ActionId REMOVE_PERSON = ActionId.of("worldguard", "remove-person");
    public static final ActionId TELEPORT = ActionId.of("worldguard", "teleport");
    public static final ActionId DELETE = ActionId.of("worldguard", "delete");

    public static final List<ActionId> ALL = List.of(SET_FLAG, SET_PRIORITY, ADD_PERSON, REMOVE_PERSON, TELEPORT, DELETE);

    private RegionActionIds() {
    }
}
