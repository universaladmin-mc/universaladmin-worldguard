package dev.universaladmin.worldguard.gui;

import dev.universaladmin.gui.ConfirmationDialog;
import dev.universaladmin.gui.GuiForm;
import dev.universaladmin.worldguard.RegionTexts;
import dev.universaladmin.worldguard.action.RegionActionIds;
import dev.universaladmin.worldguard.action.SetFlagInput;
import dev.universaladmin.worldguard.region.FlagInfo;
import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.RegionKey;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** Asks for the value of a flag, in the way that fits its type, and for whom it counts. */
final class FlagForm {

    /** What a choice answers for "not set". */
    static final String NOT_SET = "";
    private static final String VALUE = "value";
    private static final String GROUP = "group";
    private static final int LONGEST_VALUE = 2000;

    private FlagForm() {
    }

    /**
     * @param before what the flag is on the region now, or {@code null}
     */
    static void open(RegionGui gui, Player viewer, RegionKey region, FlagInfo flag, FlagValue before, Runnable afterwards) {
        open(gui, viewer, region, flag, before, null, afterwards);
    }

    /**
     * @param shown what the form says at first
     * @param problem why it is back, or {@code null}
     */
    private static void open(RegionGui gui, Player viewer, RegionKey region, FlagInfo flag, FlagValue shown, Component problem,
            Runnable afterwards) {
        RegionTexts texts = gui.texts();
        GuiForm.Builder form = GuiForm.builder(texts.text("worldguard.gui.form.title", flag.name(), region.id()));
        List<Component> about = new ArrayList<>(texts.linesIfAny("worldguard.flag.help." + flag.name()));
        if (flag.replacesMembers()) {
            about.addAll(texts.lines("worldguard.gui.form.use-members"));
        }
        if (region.global()) {
            about.addAll(texts.lines("worldguard.gui.form.global"));
        }
        if (problem != null) {
            about.addFirst(problem);
        }
        about.forEach(form::message);

        if (flag.choices().isEmpty()) {
            String now = shown == null ? "" : shown.text();
            form.text(VALUE, texts.text("worldguard.gui.form." + label(flag.type())), now, Math.max(LONGEST_VALUE, now.length()));
        } else {
            List<GuiForm.Option> values = new ArrayList<>();
            values.add(new GuiForm.Option(NOT_SET, texts.text("worldguard.gui.form.not-set")));
            for (String choice : flag.choices()) {
                values.add(new GuiForm.Option(choice, texts.value(new FlagValue(choice, null))));
            }
            form.choice(VALUE, texts.text("worldguard.gui.form.value"), values, shown == null ? NOT_SET : shown.text());
        }
        if (flag.usualGroup() != null) {
            form.choice(GROUP, texts.text("worldguard.gui.form.group"), FlagInfo.GROUPS.stream()
                    .map(group -> new GuiForm.Option(group, texts.text("worldguard.group." + group))).toList(),
                    shown == null || shown.group() == null ? flag.usualGroup() : shown.group());
        }
        form.open(viewer, texts.text("gui.confirm"), texts.text("gui.cancel"),
                response -> submit(gui, viewer, flag, input(region, flag, response), afterwards), afterwards);
    }

    private static String label(FlagInfo.Type type) {
        return switch (type) {
            case NUMBER -> "number";
            case SET -> "set";
            case LOCATION -> "location";
            default -> "text";
        };
    }

    /** What the form says as input of the action. */
    static SetFlagInput input(RegionKey region, FlagInfo flag, GuiForm.Response response) {
        String group = flag.usualGroup() == null ? null : response.textOrNull(GROUP);
        return new SetFlagInput(region, flag.name(), response.textOrNull(VALUE), flag.usualGroup() != null && flag.usualGroup().equals(group) ? null : group);
    }

    /** A flag of {@code __global__} counts for a whole world, so that asks again. */
    private static void submit(RegionGui gui, Player viewer, FlagInfo flag, SetFlagInput input, Runnable afterwards) {
        FlagValue typed = input.value() == null ? null : new FlagValue(input.value(), input.group());
        // A long text is not lost over a slip in it.
        Consumer<Component> again = problem -> open(gui, viewer, input.region(), flag, typed, problem, afterwards);
        if (!input.region().global()) {
            gui.run(viewer, RegionActionIds.SET_FLAG, input, afterwards, again);
            return;
        }
        String value = typed == null ? null : RegionTexts.shortened(typed.toString());
        ConfirmationDialog.open(viewer, gui.framework(), gui.messages(),
                value == null ? gui.texts().text("worldguard.gui.form.global-title-remove", input.flag())
                        : gui.texts().text("worldguard.gui.form.global-title", input.flag(), value),
                gui.texts().lines("worldguard.gui.form.global-confirm", input.region().world()), ConfirmationDialog.DangerLevel.WARNING,
                click -> gui.run(viewer, RegionActionIds.SET_FLAG, input, afterwards, again), click -> afterwards.run());
    }
}
