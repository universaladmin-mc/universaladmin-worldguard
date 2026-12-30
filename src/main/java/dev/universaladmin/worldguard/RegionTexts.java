package dev.universaladmin.worldguard;

import dev.universaladmin.localization.ComponentMessages;
import dev.universaladmin.localization.MessageKey;
import dev.universaladmin.localization.MessageService;
import dev.universaladmin.worldguard.region.Answer;
import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.Question;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Role;
import dev.universaladmin.worldguard.region.Situation;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/** How regions and WorldGuard's answers read, the same in the menus and in the chat. */
public final class RegionTexts {

    /** Longer values are cut in the menus; the form to change them shows all of it. */
    static final int LONGEST_VALUE = 60;

    private final MessageService messages;

    public RegionTexts(MessageService messages) {
        this.messages = messages;
    }

    /** The text with its markup, to put into another one. */
    public Object part(String key, Object... args) {
        return MessageService.markup(messages.get(MessageKey.of(key), args));
    }

    public Component text(String key, Object... args) {
        return ComponentMessages.render(messages.get(MessageKey.of(key), args));
    }

    /** A title of at most {@code width} pixels: the last argument, a name of any length, is cut if it has to be. */
    public Component title(int width, String key, Object... args) {
        Object[] shown = args.clone();
        String name = String.valueOf(args[args.length - 1]);
        shown[args.length - 1] = "";
        int rest = FontWidth.of(PlainTextComponentSerializer.plainText().serialize(text(key, shown)));
        shown[args.length - 1] = FontWidth.cut(name, width - rest);
        return text(key, shown);
    }

    /** A text of several lines: menus do not break lines on their own. */
    public List<Component> lines(String key, Object... args) {
        return messages.get(MessageKey.of(key), args).lines().map(ComponentMessages::render).toList();
    }

    /** The text, if there is one - what WorldGuard's flags do is only explained for the common ones. */
    public List<Component> linesIfAny(String key) {
        return messages.has(MessageKey.of(key)) ? lines(key) : List.of();
    }

    /** e.g. "Break blocks: no". */
    public Component verdict(Situation situation, Question question) {
        return text(verdictKey(situation, question), part("worldguard.question." + question.key()));
    }

    private static String verdictKey(Situation situation, Question question) {
        return situation.overruled(question) ? "worldguard.verdict.bypass"
                : situation.may(question) ? "worldguard.verdict.yes" : "worldguard.verdict.no";
    }

    /** Which region and flag decide, one line each. */
    public List<Component> reason(Situation situation, Question question) {
        Answer answer = situation.answer(question);
        List<Component> lines = new ArrayList<>();
        if (situation.overruled(question)) {
            lines.addAll(lines("worldguard.reason.without-bypass"));
        }
        lines.addAll(lines(reasonKey(situation, answer), reasonArgs(answer)));
        return lines;
    }

    /** The reason as one text, for the chat. */
    public Object reasonPart(Situation situation, Question question) {
        Answer answer = situation.answer(question);
        String reason = messages.get(MessageKey.of(reasonKey(situation, answer)), reasonArgs(answer)).replace("\n", " ");
        return MessageService.markup(situation.overruled(question)
                ? messages.get(MessageKey.of("worldguard.reason.without-bypass")) + " " + reason : reason);
    }

    private static String reasonKey(Situation situation, Answer answer) {
        String key = "worldguard.reason." + answer.basis().key()
                + (answer.basis() == Answer.Basis.STRANGER && situation.groupsUnknown() ? "-by-name" : "");
        return RegionKey.GLOBAL.equals(answer.region()) ? key + "-global" : key;
    }

    private static Object[] reasonArgs(Answer answer) {
        if (answer.region() == null) {
            return new Object[0];
        }
        return answer.flag() == null ? new Object[] {answer.region()}
                : new Object[] {answer.region(), answer.flag(), new FlagValue(answer.allowed() ? "allow" : "deny", answer.group()).toString()};
    }

    public Object role(Role role) {
        return part("worldguard.role." + role.key());
    }

    /** What somebody is in a region - as far as anybody knows. */
    public Object role(Situation.Here region) {
        return region.role() == Role.NONE && region.groupsUnknown() ? part("worldguard.role.none-by-name") : role(region.role());
    }

    /** e.g. {@code deny}, green or red where the value says so itself. */
    public Component value(FlagValue value) {
        return switch (value.text()) {
            case "" -> text("worldguard.flag.empty");
            case "allow", "true" -> text("worldguard.flag.good", value.text());
            case "deny", "false" -> text("worldguard.flag.bad", value.text());
            default -> text("worldguard.flag.value", shortened(value.text()));
        };
    }

    public static String shortened(String value) {
        return value.length() <= LONGEST_VALUE ? value : value.substring(0, LONGEST_VALUE - 1) + "…";
    }

    public Component size(Region region) {
        return switch (region.shape()) {
            case CUBOID -> text("worldguard.gui.region.size", region.size());
            case POLYGON -> text("worldguard.gui.region.size-polygon", region.size());
            case NONE -> text("worldguard.gui.region.size-none");
        };
    }
}
