package dev.universaladmin.worldguard;

import dev.universaladmin.core.UniversalAdmin;
import dev.universaladmin.core.UniversalAdminProvider;
import dev.universaladmin.localization.MessageBundles;
import dev.universaladmin.worldguard.bridge.WorldGuardRegions;
import java.util.Optional;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * UniversalAdmin WorldGuard: registers {@link WorldGuardModule} with UniversalAdmin. Needs UniversalAdmin 2.3 or newer
 * (API 2.3: buttons that say why they do nothing).
 */
public final class WorldGuardExtensionPlugin extends JavaPlugin {

    static final String REQUIRED_API = "2.3";

    @Override
    public void onEnable() {
        Optional<UniversalAdmin> universalAdmin = UniversalAdminProvider.find();
        if (universalAdmin.isEmpty()) {
            refuse("UniversalAdmin is not running - UniversalAdminWorldGuard needs it and disables itself.");
            return;
        }
        if (!ApiVersion.atLeast(REQUIRED_API)) {
            refuse("UniversalAdminWorldGuard needs UniversalAdmin " + REQUIRED_API + " or newer - please update it (/admin update), "
                    + "then restart the server.");
            return;
        }
        if (!getServer().getPluginManager().isPluginEnabled("WorldGuard")) {
            refuse("WorldGuard did not start - UniversalAdminWorldGuard needs it and disables itself. What went wrong is above in this log.");
            return;
        }
        ServerWhereabouts whereabouts = new ServerWhereabouts();
        getServer().getPluginManager().registerEvents(whereabouts, this);
        getServer().getPluginManager().registerEvents(new NeededPlugins(gone ->
                refuse(gone + " is switched off - UniversalAdminWorldGuard needs it and disables itself.")), this);
        MessageBundles.register(this, universalAdmin.get().messages(), "en_US", "de_DE");
        universalAdmin.get().extensions().register(this, new WorldGuardModule(new WorldGuardRegions(getLogger()), whereabouts));
        universalAdmin.get().extensions().updatesFrom(this, "universaladmin-mc/universaladmin-worldguard", "universaladmin-worldguard-");
    }

    private void refuse(String reason) {
        getLogger().severe(reason);
        getServer().getPluginManager().disablePlugin(this);
    }
}
