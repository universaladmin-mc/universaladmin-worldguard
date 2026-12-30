package dev.universaladmin.worldguard.gui;

import dev.universaladmin.gui.ConfirmationDialog;
import dev.universaladmin.gui.GuiForm;
import dev.universaladmin.worldguard.FontWidth;
import dev.universaladmin.worldguard.RegionTexts;
import dev.universaladmin.worldguard.action.RegionActionIds;
import dev.universaladmin.worldguard.action.SetFlagInput;
import dev.universaladmin.worldguard.region.FlagInfo;
import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.Region;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** Asks for the value of a flag, in the way that fits its type, and for whom it counts. */
final class FlagForm {

    /** What a choice answers for "not set". */
    static final String NOT_SET = "";
    private static final String VALUE = "value";
    private static final String GROUP = "group";
    private static final String REMOVE = "remove";
    private static final int LONGEST_VALUE = 2000;

    private FlagForm() {
    }

    /** @param region as it is now: what the flag is on it stands in the form */
    static void open(RegionGui gui, Player viewer, Region region, FlagInfo flag, Runnable afterwards) {
        open(gui, viewer, region, flag, region.flags().get(flag.name()), null, afterwards);
    }

    /**
     * @param shown what the form says at first
     * @param problem why it is back, or {@code null}
     */
    private static void open(RegionGui gui, Player viewer, Region region, FlagInfo flag, FlagValue shown, Component problem,
            Runnable afterwards) {
        RegionTexts texts = gui.texts();
        GuiForm.Builder form = GuiForm.builder(texts.title(FontWidth.FORM_TITLE, "worldguard.gui.form.title", flag.name(), region.key().id()));
        boolean empty = isEmpty(region.flags().get(flag.name()));
        List<Component> about = new ArrayList<>(texts.linesIfAny("worldguard.flag.help." + flag.name()));
        if (flag.replacesMembers()) {
            about.addAll(texts.lines("worldguard.gui.form.use-members"));
        }
        if (region.key().global()) {
            about.addAll(texts.lines("worldguard.gui.form.global"));
        }
        if (empty) {
            about.addAll(texts.lines("worldguard.gui.form.empty"));
        }
        if (problem != null) {
            about.addFirst(problem);
        }
        about.forEach(form::message);

        if (flag.choices().isEmpty()) {
            String now = shown == null ? "" : shown.text();
            form.text(VALUE, texts.text("worldguard.gui.form." + label(flag.type())), now, Math.max(LONGEST_VALUE, now.length()));
            if (empty) {
                form.toggle(REMOVE, texts.text("worldguard.gui.form.remove"), false);
            }
        } else {
            List<GuiForm.Option> values = new ArrayList<>();
            values.add(new GuiForm.Option(NOT_SET, texts.text("worldguard.gui.form.not-set")));
            for (String choice : flag.choices()) {
                values.add(new GuiForm.Option(choice, texts.value(new FlagValue(choice, null))));
            }
            if (shown != null && !flag.choices().contains(shown.text())) {
                values.add(new GuiForm.Option(shown.text(), texts.value(shown)));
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

    /** A flag can be set to nothing: an empty deny-message, for example, is one that nobody reads. */
    private static boolean isEmpty(FlagValue value) {
        return value != null && value.text().isBlank();
    }

    /**
     * What the form says as input of the action. A value that was not touched stays exactly what it is - an empty text
     * does not mean "not set" then, and spaces at its ends belong to it.
     */
    static SetFlagInput input(Region region, FlagInfo flag, GuiForm.Response response) {
        String group = flag.usualGroup() == null ? null : response.textOrNull(GROUP);
        FlagValue before = region.flags().get(flag.name());
        boolean untouched = before != null && before.text().equals(response.text(VALUE)) && !response.toggle(REMOVE);
        return new SetFlagInput(region, flag.name(), untouched ? before.text() : response.textOrNull(VALUE),
                flag.usualGroup() != null && flag.usualGroup().equals(group) ? null : group);
    }

    /** A flag of {@code __global__} counts for a whole world, so that asks again. */
    private static void submit(RegionGui gui, Player viewer, FlagInfo flag, SetFlagInput input, Runnable afterwards) {
        FlagValue typed = input.after();
        if (Objects.equals(typed, input.before())) {
            afterwards.run();
            return;
        }
        // A long text is not lost over a slip in it.
        Consumer<Component> again = problem -> open(gui, viewer, input.shown(), flag, typed, problem, afterwards);
        if (!input.region().global()) {
            gui.run(viewer, RegionActionIds.SET_FLAG, input, afterwards, again);
            return;
        }
        ConfirmationDialog.open(viewer, gui.framework(), gui.messages(), gui.texts().text("worldguard.gui.form.global-title"),
                globalChange(gui.texts(), input), ConfirmationDialog.DangerLevel.WARNING,
                click -> gui.run(viewer, RegionActionIds.SET_FLAG, input, afterwards, again), click -> afterwards.run());
    }

    /** Which flag, to what, and where: a title has no room for that. */
    static List<Component> globalChange(RegionTexts texts, SetFlagInput input) {
        List<Component> lines = new ArrayList<>(input.after() == null ? texts.lines("worldguard.gui.form.global-remove", input.flag())
                : texts.lines("worldguard.gui.form.global-set", input.flag(), RegionTexts.shortened(input.after().toString())));
        lines.addAll(texts.lines("worldguard.gui.form.global-confirm", input.region().world()));
        return lines;
    }
}
