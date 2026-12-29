package dev.universaladmin.worldguard;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.papermc.paper.plugin.configuration.PluginMeta;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class NeededPluginsTest {

    private final List<String> gone = new ArrayList<>();
    private final NeededPlugins needed = new NeededPlugins(gone::add);

    private static <T> T fake(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(NeededPluginsTest.class.getClassLoader(), new Class<?>[] {type}, handler));
    }

    private void switchedOff(String name, String... provides) {
        PluginMeta meta = fake(PluginMeta.class, (proxy, method, args) -> List.of(provides));
        needed.switchedOff(fake(Plugin.class, (proxy, method, args) -> method.getName().equals("getName") ? name : meta));
    }

    @Test
    void withoutWorldGuardOrItsWorldEditNothingWorks() {
        switchedOff("WorldGuard");
        switchedOff("WorldEdit");
        switchedOff("FastAsyncWorldEdit", "WorldEdit");

        assertEquals(List.of("WorldGuard", "WorldEdit", "WorldEdit"), gone);
    }

    @Test
    void otherPluginsDoNotMatter() {
        switchedOff("WorldGuardExtraFlags");
        switchedOff("Vault");

        assertEquals(List.of(), gone);
    }
}
