package dev.universaladmin.worldguard.gui;

import dev.universaladmin.core.PlayerNames;
import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.gui.GuiButton;
import dev.universaladmin.gui.GuiItem;
import dev.universaladmin.gui.GuiLayout;
import dev.universaladmin.gui.GuiPageId;
import dev.universaladmin.gui.GuiRenderContext;
import dev.universaladmin.worldguard.region.RegionWorld;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** The start: the worlds, how many regions each has, and whether WorldGuard is in order there. */
public final class WorldListPage extends PagedPage<RegionWorld> {

    public static final GuiPageId ID = GuiPageId.of("worldguard", "worlds");

    public WorldListPage(RegionGui gui) {
        super(ID, gui);
    }

    @Override
    protected Component title(Player viewer) {
        return text("worldguard.gui.worlds.title");
    }

    @Override
    CompletableFuture<List<RegionWorld>> load(Player viewer) {
        return CompletableFuture.completedFuture(gui.regions().worlds());
    }

    @Override
    GuiButton entry(Player viewer, RegionWorld world) {
        return switch (world.state()) {
            case OFF -> gui.refused(null, Material.GRASS_BLOCK, Component.text(world.name()), "worldguard.gui.worlds.off");
            case BROKEN -> {
                List<Component> why = gui.texts().lines("worldguard.gui.worlds.broken");
                yield GuiButton.of(GuiItem.of(Material.BARRIER, text("worldguard.gui.worlds.broken-name", world.name()), why),
                        click -> why.forEach(click.viewer()::sendMessage));
            }
            case ON -> {
                List<Component> lore = new ArrayList<>();
                if (world.savingFails()) {
                    lore.addAll(gui.texts().lines("worldguard.gui.worlds.saving-fails"));
                }
                lore.add(text("gui.hint.open"));
                yield GuiButton.of(GuiItem.of(world.savingFails() ? Material.REDSTONE_BLOCK : Material.GRASS_BLOCK,
                                text(world.regions() == 1 ? "worldguard.gui.worlds.world-one" : "worldguard.gui.worlds.world",
                                        world.name(), world.regions()), lore),
                        click -> click.open(new RegionListPage(gui, RegionListPage.Scope.world(world.name()))));
            }
        };
    }

    @Override
    GuiItem nothingHere(Player viewer) {
        return GuiItem.of(framework.icons().empty(), text("gui.empty"));
    }

    @Override
    void controls(GuiRenderContext context) {
        Player viewer = context.viewer();
        context.view().place(GuiLayout.TOOL_LEFT_1, GuiButton.of(
                GuiItem.of(Material.COMPASS, text("worldguard.gui.worlds.here"), gui.texts().lines("worldguard.gui.worlds.here-lore")),
                click -> click.open(new PlayerRegionsPage(gui, new PlayerRef(viewer.getUniqueId(), PlayerNames.real(viewer))))), viewer);
        context.view().place(GuiLayout.TOOL_RIGHT_3, RegionListPage.searchButton(gui, RegionListPage.Scope.everywhere(), true), viewer);
    }
}
