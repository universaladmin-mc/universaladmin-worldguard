package dev.universaladmin.worldguard.gui;

import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.gui.GuiButton;
import dev.universaladmin.gui.GuiClickContext;
import dev.universaladmin.gui.GuiItem;
import dev.universaladmin.gui.GuiLayout;
import dev.universaladmin.gui.GuiPageId;
import dev.universaladmin.gui.GuiRenderContext;
import dev.universaladmin.gui.GuiTextInput;
import dev.universaladmin.worldguard.region.Person;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.RegionWorld;
import dev.universaladmin.worldguard.region.Role;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Regions with search and pages: of a world, of all worlds, or those somebody is an owner or member of. */
final class RegionListPage extends PagedPage<RegionKey> {

    static final GuiPageId ID = GuiPageId.of("worldguard", "regions");

    /**
     * Which regions.
     *
     * @param world  {@code null} for all worlds
     * @param query  what the id contains, empty for every region
     * @param player only the regions of this player, or {@code null}
     */
    record Scope(String world, String query, PlayerRef player) {

        static Scope world(String world) {
            return new Scope(world, "", null);
        }

        static Scope everywhere() {
            return new Scope(null, "", null);
        }

        static Scope of(PlayerRef player) {
            return new Scope(null, "", player);
        }

        Scope searching(String query) {
            return new Scope(world, query == null ? "" : query.trim(), player);
        }
    }

    private final Scope scope;

    RegionListPage(RegionGui gui, Scope scope) {
        super(ID, gui);
        this.scope = scope;
    }

    @Override
    Component heading(int width) {
        if (scope.player() != null) {
            return gui.texts().title(width, "worldguard.gui.regions.title-of", scope.player().name());
        }
        return scope.world() == null ? text("worldguard.gui.regions.title-everywhere")
                : gui.texts().title(width, "worldguard.gui.regions.title", scope.world());
    }

    @Override
    CompletableFuture<List<RegionKey>> load(Player viewer) {
        if (scope.player() != null) {
            return gui.scheduler().supplyAsync(() -> gui.regions().of(scope.player().id()));
        }
        List<String> worlds = scope.world() != null ? List.of(scope.world()) : gui.regions().worlds().stream()
                .filter(world -> world.state() == RegionWorld.State.ON).map(RegionWorld::name).toList();
        CompletableFuture<List<RegionKey>> all = CompletableFuture.completedFuture(List.of());
        for (String world : worlds) {
            all = all.thenCombine(gui.index().search(world, scope.query()), (keys, ids) -> {
                List<RegionKey> joined = new ArrayList<>(keys);
                ids.forEach(id -> joined.add(new RegionKey(world, id)));
                return joined;
            });
        }
        return all;
    }

    @Override
    GuiButton entry(Player viewer, RegionKey key) {
        Optional<Region> found = gui.regions().find(key);
        if (found.isEmpty()) {
            return gui.refused(null, Material.OAK_FENCE, Component.text(key.id()), "worldguard.gui.regions.gone");
        }
        Region region = found.get();
        List<Component> lore = new ArrayList<>();
        if (scope.world() == null) {
            lore.add(text("worldguard.gui.regions.world", key.world()));
        }
        if (scope.player() != null) {
            boolean owner = region.owners().has(new Person.Known(scope.player().id()));
            lore.add(text("worldguard.gui.regions.role", gui.texts().role(owner ? Role.OWNER : Role.MEMBER)));
        }
        lore.add(gui.texts().size(region));
        lore.add(text("worldguard.gui.regions.priority", Integer.toString(region.priority())));
        lore.add(text("worldguard.gui.regions.people", region.owners().size(), region.members().size()));
        if (region.parent() != null) {
            lore.add(text("worldguard.gui.regions.parent", region.parent()));
        }
        lore.add(text("gui.hint.open"));
        return GuiButton.of(GuiItem.of(icon(region), Component.text(key.id(), NamedTextColor.GOLD), lore),
                click -> click.open(new RegionPage(gui, key)));
    }

    static Material icon(Region region) {
        return switch (region.shape()) {
            case CUBOID -> Material.OAK_FENCE;
            case POLYGON -> Material.FILLED_MAP;
            case NONE -> Material.PAPER;
        };
    }

    @Override
    GuiItem nothingHere(Player viewer) {
        String key = scope.player() != null ? "worldguard.gui.regions.none-of"
                : scope.query().isEmpty() ? "worldguard.gui.regions.none" : "worldguard.gui.regions.none-found";
        return GuiItem.of(framework.icons().empty(), text(key, scope.player() != null ? scope.player().name() : scope.query()),
                gui.texts().linesIfAny(key + "-lore"));
    }

    @Override
    void controls(GuiRenderContext context) {
        Player viewer = context.viewer();
        if (scope.world() != null) {
            context.view().place(GuiLayout.TOOL_LEFT_1, GuiButton.of(
                    GuiItem.of(Material.GRASS_BLOCK, text("worldguard.gui.regions.global"), gui.texts().lines("worldguard.gui.regions.global-lore")),
                    click -> click.open(new RegionPage(gui, new RegionKey(scope.world(), RegionKey.GLOBAL)))), viewer);
        }
        if (scope.player() == null) {
            if (!scope.query().isEmpty()) {
                context.view().place(GuiLayout.TOOL_RIGHT_2, GuiButton.of(
                        GuiItem.of(Material.BARRIER, text("worldguard.gui.regions.end-search")),
                        click -> new RegionListPage(gui, scope.searching("")).open(click.viewer())), viewer);
            }
            context.view().place(GuiLayout.TOOL_RIGHT_3, searchButton(gui, scope, false), viewer);
        }
    }

    /**
     * @param forward whether the results are a page of their own to come back from, or take the place of this list
     */
    static GuiButton searchButton(RegionGui gui, Scope scope, boolean forward) {
        String key = scope.world() == null ? "worldguard.gui.regions.search-everywhere" : "worldguard.gui.regions.search";
        List<Component> lore = scope.query().isEmpty() ? gui.texts().lines("worldguard.gui.regions.search-lore")
                : List.of(gui.texts().text("worldguard.gui.regions.searching", scope.query()));
        return GuiButton.of(GuiItem.of(Material.OAK_SIGN, gui.texts().text(key), lore), click -> GuiTextInput.request(click.viewer(),
                gui.texts().text(key), gui.texts().text("worldguard.gui.regions.search-label"), scope.query(),
                gui.texts().text("gui.search.submit"), gui.texts().text("gui.cancel"),
                typed -> show(click, new RegionListPage(gui, scope.searching(typed)), forward),
                () -> click.page().open(click.viewer())));
    }

    private static void show(GuiClickContext click, RegionListPage results, boolean forward) {
        if (forward) {
            click.open(results);
        } else {
            results.open(click.viewer());
        }
    }
}
