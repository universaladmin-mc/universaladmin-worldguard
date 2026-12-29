package dev.universaladmin.worldguard.gui;

import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.gui.AbstractGuiPage;
import dev.universaladmin.gui.GuiButton;
import dev.universaladmin.gui.GuiGlass;
import dev.universaladmin.gui.GuiItem;
import dev.universaladmin.gui.GuiLayout;
import dev.universaladmin.gui.GuiPageId;
import dev.universaladmin.gui.GuiRenderContext;
import dev.universaladmin.gui.GuiRows;
import dev.universaladmin.gui.GuiView;
import dev.universaladmin.worldguard.WorldGuardPermissions;
import dev.universaladmin.worldguard.region.Question;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.RegionWorld;
import dev.universaladmin.worldguard.region.Situation;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * Why somebody cannot build: what WorldGuard lets a player do where they are, which region and flag decide it, and the
 * regions there by priority. For somebody who is not on the server, or of whom the viewer must not know it, where they
 * left it.
 */
public final class PlayerRegionsPage extends AbstractGuiPage {

    static final GuiPageId ID = GuiPageId.of("worldguard", "player");
    /** Two rows of them; more regions than that at one place are only counted. */
    private static final int MOST_REGIONS = 16;

    private final RegionGui gui;
    private final PlayerRef player;

    public PlayerRegionsPage(RegionGui gui, PlayerRef player) {
        super(ID, gui.framework(), gui.messages());
        this.gui = gui;
        this.player = player;
    }

    @Override
    protected boolean mayOpen(Player viewer) {
        return viewer.hasPermission(WorldGuardPermissions.VIEW.value());
    }

    @Override
    protected Component title(Player viewer) {
        return text("worldguard.gui.player.title", player.name());
    }

    @Override
    protected void renderContent(GuiRenderContext context) {
        CompletableFuture<Optional<Situation>> asking = gui.situations().of(player, context.viewer());
        if (asking.isDone() && !asking.isCompletedExceptionally()) {
            draw(context, asking.join());
            return;
        }
        note(context.view(), GuiItem.of(framework.icons().loading(), text("gui.loading")));
        asking.whenComplete((situation, error) -> gui.scheduler().runOnMainThread(() -> {
            if (!context.view().isOpenFor(context.viewer())) {
                return;
            }
            context.view().clearContentArea();
            if (error != null) {
                gui.platform().logger().log(Level.WARNING, "Could not look up the regions around " + player.name(), error);
                note(context.view(), GuiItem.of(framework.icons().error(), text("gui.error")));
                return;
            }
            draw(context, situation);
        }));
    }

    private static void note(GuiView view, GuiItem item) {
        view.place(GuiRows.slot(1, GuiLayout.COLUMNS / 2), item);
    }

    private void draw(GuiRenderContext context, Optional<Situation> found) {
        GuiView view = context.view();
        Player viewer = context.viewer();
        GuiRows.place(view, viewer, 3, 0, GuiGlass.PURPLE, text("worldguard.gui.player.row.more"), more(found));
        if (found.isEmpty()) {
            note(view, GuiItem.of(framework.icons().empty(), text("worldguard.gui.player.nowhere", player.name()),
                    gui.texts().lines("worldguard.gui.player.nowhere-lore")));
            return;
        }
        Situation situation = found.get();
        GuiRows.place(view, viewer, 0, 0, GuiGlass.LIGHT_BLUE, text(situation.here() ? "worldguard.gui.player.row.now" : "worldguard.gui.player.row.last",
                situation.place().block(), situation.place().world()), answers(situation));
        List<GuiButton> regions = regions(situation);
        List<GuiButton> rest = GuiRows.place(view, viewer, 1, 0, GuiGlass.BLUE,
                text("worldguard.gui.player.row.regions", situation.regions().size()), regions);
        GuiRows.place(view, viewer, 2, 0, GuiGlass.BLUE, text("worldguard.gui.player.row.regions", situation.regions().size()), rest);
    }

    private List<GuiButton> answers(Situation situation) {
        List<GuiButton> buttons = new ArrayList<>();
        for (Question question : Question.values()) {
            List<Component> lore = gui.texts().reason(situation, question);
            Component name = gui.texts().verdict(situation, question);
            String region = situation.answer(question).region();
            if (region == null) {
                buttons.add(GuiButton.display(GuiItem.of(icon(question), name, lore)));
                continue;
            }
            buttons.add(GuiButton.of(GuiItem.of(icon(question), name, RegionGui.join(lore, text("worldguard.gui.player.open-region"))),
                    click -> click.open(new RegionPage(gui, new RegionKey(situation.place().world(), region)))));
        }
        String bypass = situation.bypass() == null ? "unknown" : situation.bypass() ? "yes" : "no";
        buttons.add(GuiButton.display(GuiItem.of(Boolean.TRUE.equals(situation.bypass()) ? Material.NETHER_STAR : Material.FIREWORK_STAR,
                text("worldguard.gui.player.bypass-" + bypass), gui.texts().lines("worldguard.gui.player.bypass-" + bypass + "-lore"))));
        if (situation.groupsUnknown()) {
            buttons.add(GuiButton.display(GuiItem.of(Material.WHITE_BANNER, text("worldguard.gui.player.groups-unknown"),
                    gui.texts().lines("worldguard.gui.player.groups-unknown-lore"))));
        }
        return buttons;
    }

    static Material icon(Question question) {
        return switch (question) {
            case BREAK -> Material.IRON_PICKAXE;
            case PLACE -> Material.BRICKS;
            case OPEN -> Material.CHEST;
            case USE -> Material.OAK_DOOR;
            case FIGHT -> Material.IRON_SWORD;
        };
    }

    private List<GuiButton> regions(Situation situation) {
        List<GuiButton> buttons = new ArrayList<>();
        if (situation.regions().isEmpty()) {
            boolean on = situation.world() == RegionWorld.State.ON;
            buttons.add(GuiButton.display(GuiItem.of(framework.icons().empty(), text("worldguard.gui.player.no-regions"),
                    on ? gui.texts().lines("worldguard.gui.player.no-regions-lore") : List.of())));
            return buttons;
        }
        int shown = situation.regions().size() <= MOST_REGIONS ? situation.regions().size() : MOST_REGIONS - 1;
        for (Situation.Here region : situation.regions().subList(0, shown)) {
            List<Component> lore = new ArrayList<>();
            lore.add(text("worldguard.gui.regions.role", gui.texts().role(region)));
            lore.add(text("worldguard.gui.regions.priority", Integer.toString(region.priority())));
            if (!region.covers()) {
                lore.addAll(gui.texts().lines("worldguard.gui.player.only-parent"));
            }
            lore.add(text("gui.hint.open"));
            buttons.add(GuiButton.of(GuiItem.of(region.covers() ? Material.OAK_FENCE : Material.PAPER,
                            Component.text(region.id(), NamedTextColor.GOLD), lore),
                    click -> click.open(new RegionPage(gui, new RegionKey(situation.place().world(), region.id())))));
        }
        if (shown < situation.regions().size()) {
            buttons.add(GuiButton.display(GuiItem.of(Material.BOOK, text("worldguard.gui.player.more-regions", situation.regions().size() - shown))));
        }
        return buttons;
    }

    private List<GuiButton> more(Optional<Situation> situation) {
        List<GuiButton> buttons = new ArrayList<>();
        buttons.add(GuiButton.of(GuiItem.of(Material.BOOKSHELF, text("worldguard.gui.player.own"), gui.texts().lines("worldguard.gui.player.own-lore")),
                click -> click.open(new RegionListPage(gui, RegionListPage.Scope.of(player)))));
        situation.filter(at -> at.world() == RegionWorld.State.ON).ifPresent(at -> buttons.add(GuiButton.of(
                GuiItem.of(Material.GRASS_BLOCK, text("worldguard.gui.regions.global"), gui.texts().lines("worldguard.gui.regions.global-lore")),
                click -> click.open(new RegionPage(gui, new RegionKey(at.place().world(), RegionKey.GLOBAL))))));
        return buttons;
    }
}
