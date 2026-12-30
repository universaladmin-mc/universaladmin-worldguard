package dev.universaladmin.worldguard.gui;

import dev.universaladmin.command.Arguments;
import dev.universaladmin.gui.AbstractGuiPage;
import dev.universaladmin.gui.ConfirmationDialog;
import dev.universaladmin.gui.GuiActions;
import dev.universaladmin.gui.GuiButton;
import dev.universaladmin.gui.GuiClickContext;
import dev.universaladmin.gui.GuiGlass;
import dev.universaladmin.gui.GuiItem;
import dev.universaladmin.gui.GuiLayout;
import dev.universaladmin.gui.GuiPageId;
import dev.universaladmin.gui.GuiRenderContext;
import dev.universaladmin.gui.GuiRows;
import dev.universaladmin.gui.GuiTextInput;
import dev.universaladmin.gui.GuiView;
import dev.universaladmin.worldguard.FontWidth;
import dev.universaladmin.worldguard.WorldGuardPermissions;
import dev.universaladmin.worldguard.action.DeleteInput;
import dev.universaladmin.worldguard.action.RegionActionIds;
import dev.universaladmin.worldguard.action.SetPriorityInput;
import dev.universaladmin.worldguard.region.FlagInfo;
import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.People;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Role;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** One region: what it is, who belongs to it, its flags, and everything that can be changed about it. */
public final class RegionPage extends AbstractGuiPage {

    static final GuiPageId ID = GuiPageId.of("worldguard", "region");
    /** Beside "all flags"; the rest is on that page. */
    private static final int FLAGS_SHOWN = 7;
    private static final int NAMES_SHOWN = 6;

    private final RegionGui gui;
    private final RegionKey key;

    public RegionPage(RegionGui gui, RegionKey key) {
        super(ID, gui.framework(), gui.messages());
        this.gui = gui;
        this.key = key;
    }

    @Override
    protected boolean mayOpen(Player viewer) {
        return viewer.hasPermission(WorldGuardPermissions.VIEW.value());
    }

    @Override
    protected Component title(Player viewer) {
        return heading(FontWidth.MENU_TITLE);
    }

    /** Has room for the whole name. */
    @Override
    protected GuiItem header(Player viewer) {
        return GuiItem.of(framework.style().icon(id()), heading(Integer.MAX_VALUE));
    }

    Component heading(int width) {
        return key.global() ? gui.texts().title(width, "worldguard.gui.region.title-global", key.world())
                : gui.texts().title(width, "worldguard.gui.region.title", key.id());
    }

    @Override
    protected void renderContent(GuiRenderContext context) {
        GuiView view = context.view();
        Player viewer = context.viewer();
        Optional<Region> found = gui.regions().find(key);
        if (found.isEmpty()) {
            view.place(GuiRows.slot(1, GuiLayout.COLUMNS / 2),
                    GuiItem.of(framework.icons().empty(), text("worldguard.error.no-region", key.id(), key.world())));
            return;
        }
        Region region = found.get();
        GuiRows.place(view, viewer, 0, 0, GuiGlass.LIGHT_BLUE, text("worldguard.gui.region.row.region"), facts(viewer, region));
        GuiRows.place(view, viewer, 1, 0, GuiGlass.GREEN, text("worldguard.gui.region.row.people"),
                List.of(people(viewer, region, Role.OWNER, Map.of()), people(viewer, region, Role.MEMBER, Map.of())));
        GuiRows.place(view, viewer, 2, 0, GuiGlass.BLUE, text("worldguard.gui.region.row.flags"), flags(viewer, region));
        GuiRows.place(view, viewer, 3, 0, GuiGlass.PURPLE, text("worldguard.gui.region.row.go"), List.of(teleport(region)));
        GuiRows.place(view, viewer, 3, 4, GuiGlass.RED, text("worldguard.gui.region.row.danger"), List.of(delete(region)));
        nameThePeople(context, region);
    }

    // --- What it is -------------------------------------------------------------------

    private List<GuiButton> facts(Player viewer, Region region) {
        List<GuiButton> facts = new ArrayList<>();
        if (key.global()) {
            facts.add(GuiButton.display(GuiItem.of(Material.GRASS_BLOCK, text("worldguard.gui.region.everywhere"),
                    gui.texts().lines("worldguard.gui.region.everywhere-lore"))));
            facts.add(gui.refused(null, Material.LADDER, text("worldguard.gui.region.priority-name"), "worldguard.gui.region.priority-global"));
            return facts;
        }
        List<Component> place = new ArrayList<>();
        if (region.min() != null) {
            place.add(text("worldguard.gui.region.from", region.min().toString()));
            place.add(text("worldguard.gui.region.to", region.max().toString()));
        }
        place.add(text("worldguard.gui.regions.world", key.world()));
        if (region.temporary()) {
            place.addAll(gui.texts().lines("worldguard.gui.region.temporary"));
        }
        facts.add(GuiButton.display(GuiItem.of(RegionListPage.icon(region), gui.texts().size(region), place)));

        Component priority = text("worldguard.gui.region.priority", Integer.toString(region.priority()));
        List<Component> lore = gui.texts().lines("worldguard.gui.region.priority-lore");
        facts.add(viewer.hasPermission(WorldGuardPermissions.PRIORITY.value())
                ? new GuiButton(GuiItem.of(Material.LADDER, priority, RegionGui.join(lore, text("worldguard.gui.click-to-change"))),
                        WorldGuardPermissions.PRIORITY,
                        click -> gui.lookAgain(click.viewer(), region, now -> askPriority(click.viewer(), now), () -> this.open(click.viewer())))
                : GuiButton.display(GuiItem.of(Material.LADDER, priority, lore)));
        if (region.parent() == null) {
            facts.add(GuiButton.display(GuiItem.of(Material.CHAIN_COMMAND_BLOCK, text("worldguard.gui.region.no-parent"),
                    gui.texts().lines("worldguard.gui.region.parent-lore"))));
        } else {
            facts.add(GuiButton.of(GuiItem.of(Material.CHAIN_COMMAND_BLOCK, text("worldguard.gui.region.parent", region.parent()),
                            RegionGui.join(gui.texts().lines("worldguard.gui.region.parent-lore"), text("gui.hint.open"))),
                    click -> click.open(new RegionPage(gui, new RegionKey(key.world(), region.parent())))));
        }
        return facts;
    }

    private void askPriority(Player viewer, Region region) {
        String before = Integer.toString(region.priority());
        GuiTextInput.request(viewer, gui.texts().title(FontWidth.FORM_TITLE, "worldguard.gui.region.priority-ask", key.id()),
                text("worldguard.gui.region.priority-label"), before,
                text("gui.confirm"), text("gui.cancel"),
                typed -> {
                    OptionalInt priority = Arguments.integer(typed == null ? "" : typed.trim());
                    if (priority.isEmpty()) {
                        viewer.sendMessage(text("command.error.invalid-number", typed == null ? "" : typed));
                        this.open(viewer);
                        return;
                    }
                    if (priority.getAsInt() == region.priority()) {
                        this.open(viewer);
                        return;
                    }
                    gui.run(viewer, RegionActionIds.SET_PRIORITY, new SetPriorityInput(region, priority.getAsInt()), () -> this.open(viewer));
                },
                () -> this.open(viewer));
    }

    // --- Who belongs to it ---------------------------------------------------------------

    private GuiButton people(Player viewer, Region region, Role role, Map<UUID, String> names) {
        People people = region.people(role);
        return GuiButton.of(GuiItem.of(role == Role.OWNER ? Material.GOLDEN_HELMET : Material.LEATHER_HELMET,
                        text("worldguard.gui.region." + role.key() + "s", people.size()),
                        RegionGui.join(names(gui.shown(people, viewer), names), text("gui.hint.open"))),
                click -> click.open(new PeoplePage(gui, key, role)));
    }

    /** @param names of the players, as far as they are known yet */
    List<Component> names(ShownPeople people, Map<UUID, String> names) {
        People named = people.named();
        List<Component> lines = new ArrayList<>();
        List<String> shown = Stream.concat(named.groups().stream().sorted().map(group -> "g:" + group),
                Stream.concat(named.names().stream(), named.players().stream().map(names::get).filter(Objects::nonNull))
                        .sorted(String.CASE_INSENSITIVE_ORDER)).toList();
        shown.stream().limit(NAMES_SHOWN).forEach(name -> lines.add(text("worldguard.gui.region.name", name)));
        if (people.behindNicks() > 0) {
            lines.add(text(people.behindNicks() == 1 ? "worldguard.gui.region.behind-nick" : "worldguard.gui.region.behind-nicks",
                    people.behindNicks()));
        }
        if (!shown.isEmpty() && named.size() > Math.min(shown.size(), NAMES_SHOWN)) {
            lines.add(text("worldguard.gui.region.names-more", named.size() - Math.min(shown.size(), NAMES_SHOWN)));
        }
        return lines;
    }

    /** The two buttons again, once the names of the first players are known. */
    private void nameThePeople(GuiRenderContext context, Region region) {
        for (Role role : List.of(Role.OWNER, Role.MEMBER)) {
            List<UUID> ids = gui.shown(region.people(role), context.viewer()).named().players().stream().sorted().limit(NAMES_SHOWN).toList();
            if (ids.isEmpty()) {
                continue;
            }
            gui.players().names(ids).thenAccept(names -> gui.scheduler().runOnMainThread(() -> {
                if (context.view().isOpenFor(context.viewer())) {
                    context.view().place(GuiRows.slot(1, role == Role.OWNER ? 1 : 2), people(context.viewer(), region, role, names), context.viewer());
                }
            }));
        }
    }

    // --- Flags ------------------------------------------------------------------------------

    private List<GuiButton> flags(Player viewer, Region region) {
        List<GuiButton> buttons = new ArrayList<>();
        buttons.add(GuiButton.of(GuiItem.of(Material.BOOKSHELF, text("worldguard.gui.region.flags", region.flags().size()),
                        RegionGui.join(gui.texts().lines("worldguard.gui.region.flags-lore"), text("gui.hint.open"))),
                click -> click.open(new FlagListPage(gui, key, ""))));
        for (Map.Entry<String, FlagValue> flag : region.flags().entrySet().stream().limit(FLAGS_SHOWN).toList()) {
            FlagInfo info = gui.regions().flag(flag.getKey())
                    .orElse(new FlagInfo(flag.getKey(), FlagInfo.Type.ORPHANED, List.of(), null));
            buttons.add(FlagListPage.button(gui, viewer, region, info, () -> this.open(viewer)));
        }
        return buttons;
    }

    // --- What can be done with it --------------------------------------------------------------

    private GuiButton teleport(Region region) {
        Component name = text("worldguard.gui.region.teleport");
        if (region.shape() == Region.Shape.NONE) {
            return gui.refused(WorldGuardPermissions.TELEPORT, Material.ENDER_PEARL, name, "worldguard.gui.region.teleport-nowhere");
        }
        return new GuiButton(GuiItem.of(Material.ENDER_PEARL, name, gui.texts().lines("worldguard.gui.region.teleport-lore")),
                WorldGuardPermissions.TELEPORT, click -> gui.run(click.viewer(), RegionActionIds.TELEPORT, key, () -> { }));
    }

    private GuiButton delete(Region region) {
        Component name = text("worldguard.gui.region.delete");
        if (key.global()) {
            return gui.refused(WorldGuardPermissions.DELETE, Material.TNT, name, "worldguard.error.global-delete");
        }
        return new GuiButton(GuiItem.of(Material.TNT, name, gui.texts().lines("worldguard.gui.region.delete-lore")),
                WorldGuardPermissions.DELETE,
                click -> gui.lookAgain(click.viewer(), region, now -> askDelete(click.viewer(), now), () -> this.open(click.viewer())));
    }

    /** With the number of regions that inherit from it - finding them goes through all regions of the world. */
    private void askDelete(Player viewer, Region region) {
        Consumer<List<String>> ask = GuiActions.ifStillThere(viewer, children -> confirmDelete(viewer, region, children));
        gui.scheduler().supplyAsync(() -> gui.regions().children(key)).whenComplete((children, error) -> gui.scheduler().runOnMainThread(() -> {
            if (error == null) {
                ask.accept(children);
            } else {
                gui.platform().logger().log(Level.WARNING, "Could not find the regions below " + key, error);
                viewer.sendMessage(text("gui.error"));
            }
        }));
    }

    private void confirmDelete(Player viewer, Region region, List<String> children) {
        List<Component> what = new ArrayList<>(gui.texts().lines("worldguard.gui.delete.which", key.id(), key.world()));
        what.addAll(gui.texts().lines("worldguard.gui.delete.what", region.owners().size(), region.members().size(), region.flags().size()));
        what.addAll(gui.texts().lines(children.isEmpty() ? "worldguard.gui.delete.no-children"
                : children.size() == 1 ? "worldguard.gui.delete.child" : "worldguard.gui.delete.children", children.size()));
        what.addAll(gui.texts().lines("worldguard.gui.delete.no-way-back"));
        ConfirmationDialog.open(viewer, framework, messages, gui.texts().title(FontWidth.MENU_TITLE, "worldguard.gui.delete.title", key.id()),
                what, ConfirmationDialog.DangerLevel.DANGEROUS,
                click -> gui.run(viewer, RegionActionIds.DELETE, new DeleteInput(region, children), () -> afterDeleting(click)),
                GuiClickContext::back);
    }

    /** Back to where they came from, usually the list - unless the region is still there. */
    private void afterDeleting(GuiClickContext click) {
        if (gui.regions().find(key).isPresent()) {
            this.open(click.viewer());
        } else {
            click.back();
        }
    }
}
