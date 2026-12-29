package dev.universaladmin.worldguard;

import dev.universaladmin.permission.PermissionDefault;
import dev.universaladmin.permission.PermissionDefinition;
import dev.universaladmin.permission.PermissionNode;
import java.util.List;

/** Looking and changing are separate, and so is every kind of change. All of them are for operators by default. */
public final class WorldGuardPermissions {

    public static final PermissionNode VIEW = PermissionNode.of("universaladmin.worldguard.view");
    public static final PermissionNode TELEPORT = PermissionNode.of("universaladmin.worldguard.teleport");
    public static final PermissionNode MEMBERS = PermissionNode.of("universaladmin.worldguard.members");
    public static final PermissionNode FLAGS = PermissionNode.of("universaladmin.worldguard.flags");
    public static final PermissionNode PRIORITY = PermissionNode.of("universaladmin.worldguard.priority");
    public static final PermissionNode DELETE = PermissionNode.of("universaladmin.worldguard.delete");

    static final List<PermissionDefinition> ALL = List.of(
            new PermissionDefinition(VIEW, "See WorldGuard's regions and who may do what in them", PermissionDefault.OP),
            new PermissionDefinition(TELEPORT, "Teleport into a region", PermissionDefault.OP),
            new PermissionDefinition(MEMBERS, "Add and remove owners and members of regions", PermissionDefault.OP),
            new PermissionDefinition(FLAGS, "Set and remove the flags of regions", PermissionDefault.OP),
            new PermissionDefinition(PRIORITY, "Change the priority of regions", PermissionDefault.OP),
            new PermissionDefinition(DELETE, "Delete regions", PermissionDefault.OP));

    private WorldGuardPermissions() {
    }
}
