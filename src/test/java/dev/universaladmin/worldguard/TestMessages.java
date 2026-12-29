package dev.universaladmin.worldguard;

import dev.universaladmin.localization.MessageBundles;
import dev.universaladmin.localization.MessageKey;
import dev.universaladmin.localization.MessageService;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Arrays;
import java.util.Map;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.InvalidConfigurationException;

/** One of the extension's own language files, resolved the way UniversalAdmin does it. */
public final class TestMessages implements MessageService {

    private final Map<String, String> texts;

    public TestMessages(String locale) {
        this.texts = bundled(locale);
    }

    public static Map<String, String> bundled(String locale) {
        try (InputStream in = TestMessages.class.getResourceAsStream("/lang/" + locale + ".yml")) {
            return MessageBundles.read(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalStateException(locale, e);
        }
    }

    @Override
    public String get(MessageKey key, Object... args) {
        String template = texts.getOrDefault(key.value(), "[missing: " + key.value() + "]");
        return args.length == 0 ? template : new MessageFormat(template).format(Arrays.stream(args)
                .map(arg -> arg instanceof String text ? MiniMessage.miniMessage().escapeTags(text) : arg).toArray());
    }

    @Override
    public boolean has(MessageKey key) {
        return texts.containsKey(key.value());
    }
}
