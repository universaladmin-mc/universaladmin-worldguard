package dev.universaladmin.worldguard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.universaladmin.worldguard.region.Answer;
import dev.universaladmin.worldguard.region.Answer.Basis;
import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.Place;
import dev.universaladmin.worldguard.region.Question;
import dev.universaladmin.worldguard.region.RegionWorld;
import dev.universaladmin.worldguard.region.Role;
import dev.universaladmin.worldguard.region.Situation;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

class RegionTextsTest {

    private final RegionTexts english = new RegionTexts(new TestMessages("en_US"));
    private final RegionTexts german = new RegionTexts(new TestMessages("de_DE"));

    private static Situation at(Boolean bypass, Answer... answers) {
        return new Situation(new Place("world", 1, 64, 1), bypass != null, RegionWorld.State.ON, bypass, false, List.of(), List.of(answers));
    }

    private static String plain(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text);
    }

    private static String plain(List<Component> lines) {
        return String.join(" | ", lines.stream().map(RegionTextsTest::plain).toList());
    }

    @Test
    void plainAnswers() {
        Situation situation = at(false, new Answer(Question.PLACE, false, Basis.STRANGER, "spawn", null, null),
                new Answer(Question.FIGHT, false, Basis.FLAG, "arena", "pvp", "non_members"));

        assertEquals("Place blocks: no", plain(english.verdict(situation, Question.PLACE)));
        assertEquals("Not a member of region spawn", plain(english.reason(situation, Question.PLACE)));
        assertEquals("Spieler angreifen: nein", plain(german.verdict(situation, Question.FIGHT)));
        assertEquals("Region arena: | Flag pvp ist deny (non_members)", plain(german.reason(situation, Question.FIGHT)));
    }

    @Test
    void theBypassIsSaidButNotForFighting() {
        Situation situation = at(true, new Answer(Question.PLACE, false, Basis.STRANGER, "__global__", null, null),
                new Answer(Question.FIGHT, false, Basis.FLAG, "__global__", "pvp", null));

        assertTrue(situation.may(Question.PLACE));
        assertFalse(situation.may(Question.FIGHT));
        assertEquals("Place blocks: yes, by bypass", plain(english.verdict(situation, Question.PLACE)));
        assertEquals("Without the bypass it would be no: | The whole world is protected, | and they are not a member of __global__",
                plain(english.reason(situation, Question.PLACE)));
        assertEquals("Attack players: no", plain(english.verdict(situation, Question.FIGHT)));
    }

    /** "Not a member" would be a claim that nobody can make: a group could let them in. */
    @Test
    void whoseGroupsAreUnknownIsOnlyNoMemberByName() {
        Situation.Here house = new Situation.Here("house", 0, Role.NONE, true, true);
        Situation situation = new Situation(new Place("world", 1, 64, 1), false, RegionWorld.State.ON, null, true, List.of(house),
                List.of(new Answer(Question.PLACE, false, Basis.STRANGER, "house", null, null),
                        new Answer(Question.USE, false, Basis.STRANGER, "__global__", null, null),
                        new Answer(Question.FIGHT, false, Basis.FLAG, "house", "pvp", null)));

        assertEquals("Not named in region house, | and their groups are unknown while offline", plain(english.reason(situation, Question.PLACE)));
        assertEquals("Die ganze Welt ist geschützt. Nicht namentlich | in __global__, Gruppen sind offline unbekannt",
                plain(german.reason(situation, Question.USE)));
        assertEquals("Region house: | flag pvp is deny", plain(english.reason(situation, Question.FIGHT)));
        assertEquals("Is neither owner nor member by name here", plain(english.text("worldguard.gui.regions.role", english.role(house))));
        assertEquals("Is member here", plain(english.text("worldguard.gui.regions.role", english.role(new Situation.Here("house", 0, Role.MEMBER, true, true)))));
    }

    @Test
    void anEmptyValueIsNotInvisible() {
        assertEquals("(empty)", plain(english.value(new FlagValue("", null))));
    }

    /** Offline nobody knows about the bypass, so the regions' answer stands. */
    @Test
    void anUnknownBypassAllowsNothing() {
        assertFalse(at(null, new Answer(Question.PLACE, false, Basis.STRANGER, "spawn", null, null)).may(Question.PLACE));
    }

    /** Region names cannot contain it, but the values of flags are typed by people. */
    @Test
    void valuesAreNotReadAsMarkup() {
        assertEquals("<red>Welcome", plain(english.value(new FlagValue("<red>Welcome", null))));
        assertEquals(RegionTexts.LONGEST_VALUE, plain(english.value(new FlagValue("x".repeat(500), null))).length());
    }

    @Test
    void whatAFlagDoesIsSaidWhereThereIsAText() {
        assertFalse(english.linesIfAny("worldguard.flag.help.pvp").isEmpty());
        assertEquals(List.of(), english.linesIfAny("worldguard.flag.help.flag-of-another-plugin"));
    }
}
