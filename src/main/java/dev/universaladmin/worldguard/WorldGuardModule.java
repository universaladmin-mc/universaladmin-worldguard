package dev.universaladmin.worldguard;

import dev.universaladmin.action.ActionDefinition;
import dev.universaladmin.action.ActionResult;
import dev.universaladmin.action.ActionTarget;
import dev.universaladmin.action.AuditDetails;
import dev.universaladmin.audit.AuditPosition;
import dev.universaladmin.core.UniversalAdmin;
import dev.universaladmin.gui.GuiGlass;
import dev.universaladmin.module.GuiIcon;
import dev.universaladmin.module.MenuGroup;
import dev.universaladmin.module.Module;
import dev.universaladmin.module.ModuleContext;
import dev.universaladmin.module.ModuleDescriptor;
import dev.universaladmin.module.ModuleId;
import dev.universaladmin.scheduler.TaskScheduler;
import dev.universaladmin.worldguard.action.DeleteInput;
import dev.universaladmin.worldguard.action.Deleted;
import dev.universaladmin.worldguard.action.PersonInput;
import dev.universaladmin.worldguard.action.RegionActions;
import dev.universaladmin.worldguard.action.SetFlagInput;
import dev.universaladmin.worldguard.action.SetPriorityInput;
import dev.universaladmin.worldguard.action.TeleportAction;
import dev.universaladmin.worldguard.gui.RegionGui;
import dev.universaladmin.worldguard.gui.RegionsProfileEntry;
import dev.universaladmin.worldguard.gui.WorldListPage;
import dev.universaladmin.worldguard.region.Change;
import dev.universaladmin.worldguard.region.Place;
import dev.universaladmin.worldguard.region.RegionIndex;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Regions;
import java.util.List;
import java.util.Optional;

/**
 * Everything UniversalAdmin WorldGuard adds: the regions in the menu, who may do what and why on every profile and in
 * the chat, and the changes as actions with a permission each and an entry in the audit log.
 */
final class WorldGuardModule implements Module {

    static final ModuleId ID = ModuleId.of("worldguard", "regions");

    private static final ModuleDescriptor DESCRIPTOR = ModuleDescriptor.builder(ID, "WorldGuard")
            .description("WorldGuard regions: who may do what where and why, flags, members and priorities.")
            .icon(new GuiIcon("oak_fence", "Regions"))
            .menu(WorldListPage.ID, WorldGuardPermissions.VIEW)
            .menuOrder(65)
            .menuGroup(MenuGroup.SERVER)
            .color(GuiGlass.GREEN)
            .build();

    private final Regions regions;
    private final Situations.Whereabouts whereabouts;

    WorldGuardModule(Regions regions, Situations.Whereabouts whereabouts) {
        this.regions = regions;
        this.whereabouts = whereabouts;
    }

    @Override
    public ModuleDescriptor descriptor() {
        return DESCRIPTOR;
    }

    @Override
    public void onEnable(ModuleContext context) {
        UniversalAdmin platform = context.platform();
        TaskScheduler scheduler = platform.scheduler();
        RegionIndex index = new RegionIndex(regions, scheduler);
        WorldGuardPermissions.ALL.forEach(context::registerPermission);
        actions(regions, index, scheduler).forEach(context::registerAction);

        RegionGui gui = new RegionGui(platform, regions, index, new Situations(regions, scheduler, whereabouts),
                PlayerLookup.of(platform.services(), scheduler), new RegionTexts(platform.messages()));
        context.registerPage(new WorldListPage(gui));
        context.registerPlayerMenuEntry(new RegionsProfileEntry(gui));
        context.registerCommand(new RegionCommand(gui));
    }

    /**
     * Every action is about a region, not about a player: ranks do not decide whether somebody may be a member. Values
     * before and after go into the audit log, for a deleted region everything it was.
     */
    static List<ActionDefinition<?, ?>> actions(Regions regions, RegionIndex index, TaskScheduler scheduler) {
        String module = ID.key().name();
        return List.of(
                ActionDefinition.builder(new RegionActions.SetFlag(regions, scheduler))
                        .permission(WorldGuardPermissions.FLAGS)
                        .module(module)
                        .target(in -> target(in.region()))
                        .auditArgs(in -> List.of(in.region().world(), in.flag(), in.value() == null ? "text:worldguard.flag.none" : in.text()))
                        .auditSummary(in -> in.value() == null ? "Removed the flag " + in.flag() + " from region " + in.region().id()
                                : "Set the flag " + in.flag() + " of region " + in.region().id() + " to " + in.text())
                        .auditDetails((SetFlagInput in, ActionResult<Change> result) -> change(in.region(), result))
                        .build(),
                ActionDefinition.builder(new RegionActions.SetPriority(regions, scheduler))
                        .permission(WorldGuardPermissions.PRIORITY)
                        .module(module)
                        .target(in -> target(in.region()))
                        .auditArgs(in -> List.of(in.region().world(), Integer.toString(in.priority())))
                        .auditSummary(in -> "Set the priority of region " + in.region().id() + " to " + in.priority())
                        .auditDetails((SetPriorityInput in, ActionResult<Change> result) -> change(in.region(), result))
                        .build(),
                person(new RegionActions.ChangePeople(regions, scheduler, true), true),
                person(new RegionActions.ChangePeople(regions, scheduler, false), false),
                ActionDefinition.builder(new TeleportAction(regions, scheduler))
                        .permission(WorldGuardPermissions.TELEPORT)
                        .module(module)
                        .target(WorldGuardModule::target)
                        .auditArgs(in -> List.of(in.world()))
                        .auditSummary(in -> "Teleported into region " + in.id())
                        .auditDetails((RegionKey in, ActionResult<Place> result) -> {
                            AuditDetails.Builder details = AuditDetails.builder().world(in.world());
                            if (result instanceof ActionResult.Success<Place> success) {
                                Place place = success.value();
                                details.world(place.world()).position(new AuditPosition(place.x(), place.y(), place.z()));
                            }
                            return details.build();
                        })
                        .build(),
                ActionDefinition.builder(new RegionActions.Delete(regions, index, scheduler))
                        .permission(WorldGuardPermissions.DELETE)
                        .module(module)
                        .target(in -> target(in.region()))
                        .auditArgs(in -> List.of(in.region().world()))
                        .auditSummary(in -> "Deleted region " + in.region().id() + " in world " + in.region().world())
                        .auditDetails((DeleteInput in, ActionResult<Deleted> result) -> {
                            AuditDetails.Builder details = AuditDetails.builder().world(in.region().world());
                            if (result instanceof ActionResult.Success<Deleted> success) {
                                details.metadata(RegionActions.everything(success.value()));
                            }
                            return details.build();
                        })
                        .build());
    }

    private static ActionDefinition<PersonInput, Void> person(RegionActions.ChangePeople action, boolean add) {
        return ActionDefinition.builder(action)
                .permission(WorldGuardPermissions.MEMBERS)
                .module(ID.key().name())
                .target(in -> target(in.region()))
                .auditArgs(in -> List.of(in.region().world(), in.name(), "text:worldguard.role." + in.role().key()))
                .auditSummary(in -> (add ? "Added " : "Removed ") + in.name() + (add ? " as " : " from the ") + in.role().key()
                        + (add ? " to region " : "s of region ") + in.region().id())
                .auditDetails((in, result) -> {
                    AuditDetails.Builder details = AuditDetails.builder().world(in.region().world());
                    String who = in.name() + " (" + in.role().key() + ")";
                    return (add ? details.newValue(who) : details.oldValue(who)).metadata(RegionActions.about(in)).build();
                })
                .build();
    }

    private static Optional<ActionTarget> target(RegionKey region) {
        return Optional.of(ActionTarget.of("region", region.world() + "/" + region.id(), region.id()));
    }

    private static AuditDetails change(RegionKey region, ActionResult<Change> result) {
        AuditDetails.Builder details = AuditDetails.builder().world(region.world());
        if (result instanceof ActionResult.Success<Change> success) {
            details.oldValue(success.value().before()).newValue(success.value().after());
        }
        return details.build();
    }
}
