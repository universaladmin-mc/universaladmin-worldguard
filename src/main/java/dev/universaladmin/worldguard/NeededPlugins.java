package dev.universaladmin.worldguard;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

/**
 * Notices when a plugin that this extension cannot work without is switched off while the server runs. Every question to
 * WorldGuard would be an error from then on, also the one for the button on UniversalAdmin's player profile.
 */
final class NeededPlugins implements Listener {

    private static final List<String> NEEDED = List.of("WorldGuard", "WorldEdit");

    private final Consumer<String> gone;

    /** @param gone gets the name of the plugin that is switched off, before it is */
    NeededPlugins(Consumer<String> gone) {
        this.gone = gone;
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        switchedOff(event.getPlugin());
    }

    void switchedOff(Plugin plugin) {
        // FastAsyncWorldEdit stands in for WorldEdit under its own name.
        Stream.concat(Stream.of(plugin.getName()), plugin.getPluginMeta().getProvidedPlugins().stream())
                .filter(NEEDED::contains).findFirst().ifPresent(gone);
    }
}
