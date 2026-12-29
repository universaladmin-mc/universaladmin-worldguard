package dev.universaladmin.worldguard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.universaladmin.worldguard.action.RegionActionIds;
import dev.universaladmin.worldguard.region.Answer;
import dev.universaladmin.worldguard.region.FlagInfo;
import dev.universaladmin.worldguard.region.Question;
import dev.universaladmin.worldguard.region.RegionWorld;
import dev.universaladmin.worldguard.region.Role;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class PluginFilesTest {

    private static final Map<String, String> ENGLISH = TestMessages.bundled("en_US");
    private static final Map<String, String> GERMAN = TestMessages.bundled("de_DE");
    /** A menu does not break lines: what is longer than this runs out of the picture on small screens. */
    private static final int LONGEST_LINE = 50;

    @Test
    void bothLanguagesHaveTheSameTextsWithTheSameValues() {
        assertEquals(ENGLISH.keySet(), GERMAN.keySet());
        ENGLISH.forEach((key, text) -> {
            assertEquals(placeholders(text), placeholders(GERMAN.get(key)), key);
            if (!placeholders(text).isEmpty()) {
                // A single apostrophe would swallow the value behind it.
                assertFalse(new MessageFormat(text).format(new Object[] {"a", "b", "c", "d", "e"}).contains("{"), key);
                assertFalse(new MessageFormat(GERMAN.get(key)).format(new Object[] {"a", "b", "c", "d", "e"}).contains("{"), key);
            }
        });
    }

    @Test
    void everyTextTheCodeNamesExists() throws IOException {
        Pattern whole = Pattern.compile("\"(worldguard\\.[a-z.-]+[a-z])\"(?! \\+)");
        Set<String> missing = new TreeSet<>();
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            for (Path source : sources.filter(path -> path.toString().endsWith(".java")).toList()) {
                Matcher matcher = whole.matcher(Files.readString(source));
                while (matcher.find()) {
                    if (!ENGLISH.containsKey(matcher.group(1))) {
                        missing.add(source.getFileName() + ": " + matcher.group(1));
                    }
                }
            }
        }
        assertEquals(Set.of(), missing);
    }

    /** The texts whose keys are put together from a value. */
    @Test
    void everyPossibleValueHasItsText() {
        Set<String> wanted = new TreeSet<>();
        for (Question question : Question.values()) {
            wanted.add("worldguard.question." + question.key());
        }
        for (Answer.Basis basis : Answer.Basis.values()) {
            wanted.add("worldguard.reason." + basis.key());
        }
        for (Answer.Basis basis : List.of(Answer.Basis.FLAG, Answer.Basis.OWNER, Answer.Basis.MEMBER, Answer.Basis.STRANGER)) {
            wanted.add("worldguard.reason." + basis.key() + "-global");
        }
        wanted.add("worldguard.reason." + Answer.Basis.STRANGER.key() + "-by-name");
        wanted.add("worldguard.reason." + Answer.Basis.STRANGER.key() + "-by-name-global");
        for (Role role : Role.values()) {
            wanted.add("worldguard.role." + role.key());
        }
        for (Role role : List.of(Role.OWNER, Role.MEMBER)) {
            for (String key : List.of("result.added-", "result.removed-", "error.already-", "error.not-",
                    "gui.people.title-", "gui.people.none-", "gui.people.remove-")) {
                wanted.add("worldguard." + key + role.key());
            }
            wanted.add("worldguard.gui.people.none-" + role.key() + "-lore");
            wanted.add("worldguard.gui.region." + role.key() + "s");
            wanted.add("worldguard.command.info." + role.key() + "s");
        }
        FlagInfo.GROUPS.forEach(group -> wanted.add("worldguard.group." + group));
        for (RegionWorld.State state : RegionWorld.State.values()) {
            wanted.add("worldguard.command.worlds." + state.name().toLowerCase(Locale.ROOT));
        }
        for (String input : List.of("text", "number", "set", "location")) {
            wanted.add("worldguard.gui.form." + input);
        }
        RegionActionIds.ALL.forEach(action -> {
            wanted.add("audit.entry." + action.toString().replace(':', '.') + ".title");
            wanted.add("audit.entry." + action.toString().replace(':', '.') + ".text");
        });
        wanted.add("menu." + WorldGuardModule.ID.toString().replace(':', '.') + ".name");
        wanted.add("menu." + WorldGuardModule.ID.toString().replace(':', '.') + ".description");
        wanted.removeAll(ENGLISH.keySet());
        assertEquals(Set.of(), wanted);
    }

    @Test
    void noTextIsLeftOver() throws IOException {
        StringBuilder code = new StringBuilder();
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            for (Path source : sources.filter(path -> path.toString().endsWith(".java")).toList()) {
                code.append(Files.readString(source));
            }
        }
        Set<String> unused = new TreeSet<>();
        for (String key : ENGLISH.keySet()) {
            // Either the whole key is in the code, or its beginning up to a dot or dash with something put behind it.
            boolean used = !key.startsWith("worldguard.") || code.indexOf("\"" + key + "\"") >= 0
                    || code.indexOf("\"text:" + key + "\"") >= 0
                    || key.endsWith("-lore") && code.indexOf("\"" + key.substring(0, key.length() - "-lore".length()) + "\"") >= 0;
            for (int end = key.length() - 1; !used && end > 0; end--) {
                used = (key.charAt(end - 1) == '.' || key.charAt(end - 1) == '-') && end > "worldguard.".length()
                        && code.indexOf("\"" + key.substring(0, end) + "\" +") >= 0;
            }
            if (!used && !key.startsWith("worldguard.reason.") && !key.startsWith("worldguard.gui.form.")
                    && !key.startsWith("worldguard.result.") && !key.startsWith("worldguard.error.")) {
                unused.add(key);
            }
        }
        assertEquals(Set.of(), unused);
    }

    @Test
    void linesInMenusAreShort() {
        for (Map<String, String> texts : List.of(ENGLISH, GERMAN)) {
            texts.forEach((key, text) -> {
                if (key.startsWith("worldguard.gui.form.use-members") || key.equals("worldguard.gui.form.global")) {
                    return; // shown in a form, which breaks lines
                }
                if (key.startsWith("worldguard.gui.") || key.startsWith("worldguard.reason.") || key.startsWith("worldguard.flag.")) {
                    text.lines().forEach(line -> {
                        String shown = PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage().deserialize(line))
                                .replaceAll("\\{\\d}", "12345").replace("''", "'");
                        assertTrue(shown.length() <= LONGEST_LINE, key + " has " + shown.length() + ": " + shown);
                    });
                }
            });
        }
    }

    @Test
    void thePluginFileIsComplete() {
        YamlConfiguration plugin = YamlConfiguration.loadConfiguration(
                new InputStreamReader(getClass().getResourceAsStream("/plugin.yml"), StandardCharsets.UTF_8));

        assertEquals(WorldGuardExtensionPlugin.class.getName(), plugin.getString("main"));
        assertEquals("1.21.7", plugin.getString("api-version"));
        assertEquals(List.of("UniversalAdmin", "WorldGuard"), plugin.getStringList("depend"));
        assertFalse(plugin.getString("version").contains("$"), plugin.getString("version"));
    }

    @Test
    void versionsCompareNumerically() {
        assertTrue(ApiVersion.compare("2.10", "2.3") > 0);
        assertTrue(ApiVersion.compare("2.2", "2.3") < 0);
        assertEquals(0, ApiVersion.compare("2.3", "2.3.0"));
    }

    private static Set<String> placeholders(String text) {
        Set<String> result = new TreeSet<>();
        Matcher matcher = Pattern.compile("\\{\\d+}").matcher(text);
        while (matcher.find()) {
            result.add(matcher.group());
        }
        return result;
    }
}
