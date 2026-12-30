package dev.universaladmin.worldguard.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.core.UniversalAdmin;
import dev.universaladmin.worldguard.FontWidth;
import dev.universaladmin.worldguard.FontWidthTest;
import dev.universaladmin.worldguard.RegionTexts;
import dev.universaladmin.worldguard.TestMessages;
import dev.universaladmin.worldguard.action.SetFlagInput;
import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.People;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Role;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What stands on the window of a menu fits there, however long the names in it are. */
class TitlesTest {

    private static final String LONG = "stadtteil-am-alten-hafen-grundstueck-17";

    private static RegionGui gui(String locale) {
        TestMessages messages = new TestMessages(locale);
        UniversalAdmin platform = (UniversalAdmin) Proxy.newProxyInstance(TitlesTest.class.getClassLoader(), new Class<?>[] {UniversalAdmin.class},
                (proxy, method, args) -> method.getName().equals("messages") ? messages : null);
        return new RegionGui(platform, null, null, null, null, new RegionTexts(messages));
    }

    private static String plain(Component text) {
        return PlainTextComponentSerializer.plainText().serialize(text);
    }

    private static String plain(List<Component> lines) {
        return lines.stream().map(TitlesTest::plain).collect(Collectors.joining(" | "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_US", "de_DE"})
    void ofPagesFitTheWindow(String locale) {
        RegionGui gui = gui(locale);
        RegionKey region = new RegionKey("world", LONG);
        PlayerRef player = new PlayerRef(UUID.randomUUID(), "Wolfgang_Mueller");
        List<IntFunction<Component>> named = List.of(new RegionPage(gui, region)::heading, new FlagListPage(gui, region, "")::heading,
                new PeoplePage(gui, region, Role.OWNER)::heading, new PeoplePage(gui, region, Role.MEMBER)::heading,
                new RegionPage(gui, new RegionKey(LONG, RegionKey.GLOBAL))::heading, new RegionListPage(gui, RegionListPage.Scope.world(LONG))::heading);

        for (IntFunction<Component> heading : named) {
            String title = plain(heading.apply(FontWidth.MENU_TITLE));
            FontWidthTest.assertFits(title);
            assertTrue(title.contains("stadt") && title.endsWith("17"), title);
            assertTrue(plain(heading.apply(Integer.MAX_VALUE)).endsWith(LONG), "in the header there is room for all of it");
        }
        for (String world : List.of("world", "world_nether", "world_the_end", "world_the_nether")) {
            assertTrue(plain(new RegionPage(gui, new RegionKey(world, RegionKey.GLOBAL)).heading(FontWidth.MENU_TITLE)).endsWith(world));
        }
        assertTrue(plain(new RegionListPage(gui, RegionListPage.Scope.of(player)).heading(FontWidth.MENU_TITLE)).endsWith(player.name()));
        FontWidthTest.assertFits(plain(new RegionListPage(gui, RegionListPage.Scope.of(player)).heading(FontWidth.MENU_TITLE)));
        FontWidthTest.assertFits(plain(new RegionListPage(gui, RegionListPage.Scope.everywhere()).heading(FontWidth.MENU_TITLE)));
        FontWidthTest.assertFits(plain(new PlayerRegionsPage(gui, player).title(null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_US", "de_DE"})
    void ofQuestionsFitTheWindow(String locale) {
        RegionTexts texts = new RegionTexts(new TestMessages(locale));

        for (String key : List.of("people.global-title", "people.global-open-title", "form.global-title")) {
            String title = plain(texts.text("worldguard.gui." + key));
            FontWidthTest.assertFits(title);
            assertTrue(title.indexOf('{') < 0, title);
        }
        for (String key : List.of("delete.title", "people.remove-title")) {
            FontWidthTest.assertFits(plain(texts.title(FontWidth.MENU_TITLE, "worldguard.gui." + key, LONG)));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_US", "de_DE"})
    void theQuestionForTheWholeWorldSaysWhatChangesInItsLines(String locale) {
        RegionTexts texts = new RegionTexts(new TestMessages(locale));
        Region world = new Region(new RegionKey("world", RegionKey.GLOBAL), Region.Shape.NONE, null, null, List.of(), 0, null, People.NOBODY,
                People.NOBODY, Map.of("greeting", new FlagValue("Hi", null)), false);
        boolean english = locale.equals("en_US");
        String everywhere = english ? "It counts everywhere in world | where no region says otherwise."
                : "Es gilt überall in world, | wo keine Region etwas anderes sagt.";

        assertEquals((english ? "Flag: greeting | New value: Welcome to our <server> | " : "Flag: greeting | Neuer Wert: Welcome to our <server> | ")
                + everywhere, plain(FlagForm.globalChange(texts, new SetFlagInput(world, "greeting", "Welcome to our <server>", null))));
        assertEquals((english ? "Flag: greeting | It is not set any more then. | " : "Flag: greeting | Es ist dann nicht mehr gesetzt. | ")
                + everywhere, plain(FlagForm.globalChange(texts, new SetFlagInput(world, "greeting", null, null))));
    }

    /** The buttons for that are only there with the permission for them. */
    @ParameterizedTest
    @ValueSource(strings = {"en_US", "de_DE"})
    void nobodyIsSentToAButtonTheyDoNotHave(String locale) {
        PeoplePage owners = new PeoplePage(gui(locale), new RegionKey("world", "spawn"), Role.OWNER);
        PeoplePage members = new PeoplePage(gui(locale), new RegionKey("world", "spawn"), Role.MEMBER);
        String button = locale.equals("en_US") ? " | Add somebody below on the right." : " | Hinzufügen geht unten rechts.";

        for (PeoplePage page : List.of(owners, members)) {
            String helper = plain(page.nobodyHere(viewer("universaladmin.worldguard.view")));
            assertTrue(!helper.isEmpty() && !helper.contains(button.substring(3)), helper);
            assertEquals(helper + button, plain(page.nobodyHere(viewer("universaladmin.worldguard.members"))));
        }
    }

    private static Player viewer(String permission) {
        return (Player) Proxy.newProxyInstance(TitlesTest.class.getClassLoader(), new Class<?>[] {Player.class},
                (proxy, method, args) -> method.getName().equals("hasPermission") && permission.equals(args[0]));
    }
}
