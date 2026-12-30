package dev.universaladmin.worldguard.gui;

import dev.universaladmin.action.ActionId;
import dev.universaladmin.action.ActionResult;
import dev.universaladmin.action.ActionResult.FailureReason;
import dev.universaladmin.core.UniversalAdmin;
import dev.universaladmin.gui.GuiActions;
import dev.universaladmin.gui.GuiButton;
import dev.universaladmin.gui.GuiFramework;
import dev.universaladmin.gui.GuiItem;
import dev.universaladmin.localization.ComponentMessages;
import dev.universaladmin.localization.MessageKey;
import dev.universaladmin.localization.MessageService;
import dev.universaladmin.permission.PermissionNode;
import dev.universaladmin.scheduler.TaskScheduler;
import dev.universaladmin.status.Nicks;
import dev.universaladmin.worldguard.PlayerLookup;
import dev.universaladmin.worldguard.RegionTexts;
import dev.universaladmin.worldguard.Situations;
import dev.universaladmin.worldguard.region.People;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionIndex;
import dev.universaladmin.worldguard.region.Regions;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** What every page of this extension needs. */
public record RegionGui(UniversalAdmin platform, Regions regions, RegionIndex index, Situations situations, PlayerLookup players,
                        RegionTexts texts) {

    GuiFramework framework() {
        return platform.guiFramework();
    }

    MessageService messages() {
        return platform.messages();
    }

    TaskScheduler scheduler() {
        return platform.scheduler();
    }

    /** The owners or members of a region as {@code viewer} may read them. Main thread. */
    ShownPeople shown(People people, Player viewer) {
        return ShownPeople.of(people, viewer, platform.services().get(Nicks.class).map(Nicks::active).orElse(List.of()));
    }

    /**
     * What every click that changes something starts with: the page may have been drawn long ago. Goes on with the
     * region as it is now - or says that it is gone, or another one with its name, and does {@code instead}.
     */
    void lookAgain(Player viewer, Region shown, Consumer<Region> then, Runnable instead) {
        Optional<Region> now = regions.find(shown.key());
        if (now.isPresent() && now.get().samePlace(shown)) {
            then.accept(now.get());
            return;
        }
        viewer.sendMessage(now.isEmpty() ? texts.text("worldguard.error.no-region", shown.key().id(), shown.key().world())
                : texts.text("worldguard.error.changed", shown.key().id()));
        instead.run();
    }

    /** Runs an action, says in the chat what it did or why it did not, and then usually draws the page again. */
    <I> void run(Player viewer, ActionId action, I input, Runnable afterwards) {
        GuiActions.runAndReport(platform.actionExecutor(), scheduler(), messages(), viewer, action, input,
                MessageKey.of("command.done"), afterwards);
    }

    /**
     * The same for something that was typed in a form: if it is no good, {@code again} gets the reason and brings the
     * form back, instead of the page.
     */
    <I> void run(Player viewer, ActionId action, I input, Runnable afterwards, Consumer<Component> again) {
        Runnable next = GuiActions.ifStillThere(viewer, afterwards);
        Consumer<Component> back = GuiActions.ifStillThere(viewer, again);
        platform.actionExecutor().<I, Object>execute(action, GuiActions.contextFor(viewer), input)
                .whenComplete((result, error) -> scheduler().runOnMainThread(() -> {
                    if (!viewer.isOnline()) {
                        return;
                    }
                    if (error != null) {
                        platform.logger().log(Level.SEVERE, action + " failed unexpectedly", error);
                        viewer.sendMessage(texts.text("gui.error"));
                        next.run();
                        return;
                    }
                    GuiActions.report(viewer, messages(), result, null);
                    if (result instanceof ActionResult.Failure<Object> failure && failure.reason() == FailureReason.VALIDATION) {
                        back.accept(ComponentMessages.render(GuiActions.failureText(messages(), failure)));
                    } else {
                        next.run();
                    }
                }));
    }

    /**
     * A button that keeps its place although it does nothing here: grey with the reason, which a click says as well.
     *
     * @param permission who sees it at all, {@code null} for everybody
     */
    GuiButton refused(PermissionNode permission, Material material, Component name, String reasonKey, Object... args) {
        Component reason = texts.text(reasonKey, args);
        return new GuiButton(GuiItem.of(material, name).unavailable(reason), permission, click -> click.viewer().sendMessage(reason));
    }

    static List<Component> join(List<Component> lines, Component more) {
        List<Component> joined = new ArrayList<>(lines);
        joined.add(more);
        return joined;
    }
}
