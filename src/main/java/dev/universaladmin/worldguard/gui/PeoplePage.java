package dev.universaladmin.worldguard.gui;

import dev.universaladmin.action.ActionId;
import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.gui.ConfirmationDialog;
import dev.universaladmin.gui.GuiActions;
import dev.universaladmin.gui.GuiButton;
import dev.universaladmin.gui.GuiClickContext;
import dev.universaladmin.gui.GuiGlass;
import dev.universaladmin.gui.GuiItem;
import dev.universaladmin.gui.GuiLayout;
import dev.universaladmin.gui.GuiPageId;
import dev.universaladmin.gui.GuiRenderContext;
import dev.universaladmin.gui.GuiTextInput;
import dev.universaladmin.worldguard.FontWidth;
import dev.universaladmin.worldguard.WorldGuardPermissions;
import dev.universaladmin.worldguard.action.PersonInput;
import dev.universaladmin.worldguard.action.RegionActionIds;
import dev.universaladmin.worldguard.region.Person;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Role;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** The owners or the members of a region: players and permission groups. */
final class PeoplePage extends PagedPage<PeoplePage.Entry> {

    static final GuiPageId ID = GuiPageId.of("worldguard", "people");
    private static final int LONGEST_NAME = 64;

    sealed interface Entry {

        /** @param region as it was when the page was drawn */
        record Somebody(Region region, Person person, String name) implements Entry {
        }

        /** Those who are only counted: nothing here says who they are, and nothing removes them. */
        record BehindNicks(int count) implements Entry {
        }
    }

    private final RegionKey key;
    private final Role role;

    PeoplePage(RegionGui gui, RegionKey key, Role role) {
        super(ID, gui);
        this.key = key;
        this.role = role;
    }

    @Override
    Component heading(int width) {
        return gui.texts().title(width, "worldguard.gui.people.title-" + role.key(), key.id());
    }

    @Override
    CompletableFuture<List<Entry>> load(Player viewer) {
        Optional<Region> found = gui.regions().find(key);
        if (found.isEmpty()) {
            return CompletableFuture.completedFuture(List.of());
        }
        Region region = found.get();
        ShownPeople people = gui.shown(region.people(role), viewer);
        if (people.named().players().isEmpty()) {
            return CompletableFuture.completedFuture(entries(region, people, Map.of()));
        }
        return gui.players().names(people.named().players()).thenApply(names -> entries(region, people, names));
    }

    /** Groups first, then everybody by name, and at the end those without one. */
    private static List<Entry> entries(Region region, ShownPeople people, Map<UUID, String> names) {
        List<Entry> entries = new ArrayList<>(people.named().all().stream().map(person -> new Entry.Somebody(region, person, switch (person) {
            case Person.Group group -> group.name();
            case Person.Named named -> named.name();
            case Person.Known known -> names.getOrDefault(known.id(), known.id().toString());
        })).sorted(Comparator.comparing((Entry.Somebody entry) -> !(entry.person() instanceof Person.Group))
                .thenComparing(Entry.Somebody::name, String.CASE_INSENSITIVE_ORDER)).toList());
        if (people.behindNicks() > 0) {
            entries.add(new Entry.BehindNicks(people.behindNicks()));
        }
        return entries;
    }

    @Override
    GuiButton entry(Player viewer, Entry entry) {
        return switch (entry) {
            case Entry.Somebody somebody -> entry(viewer, somebody);
            case Entry.BehindNicks hidden -> GuiButton.display(GuiItem.of(Material.PLAYER_HEAD,
                    text(hidden.count() == 1 ? "worldguard.gui.people.behind-nick" : "worldguard.gui.people.behind-nicks", hidden.count()),
                    gui.texts().lines("worldguard.gui.people.behind-nick-lore")));
        };
    }

    private GuiButton entry(Player viewer, Entry.Somebody entry) {
        boolean may = viewer.hasPermission(WorldGuardPermissions.MEMBERS.value());
        List<Component> lore = may ? List.of(text("worldguard.gui.people.click-to-remove")) : List.of();
        GuiItem item = switch (entry.person()) {
            case Person.Group group -> GuiItem.of(Material.WHITE_BANNER, text("worldguard.gui.people.group", entry.name()), lore);
            case Person.Named named -> GuiItem.of(Material.NAME_TAG, Component.text(entry.name()), lore);
            case Person.Known known -> GuiItem.playerHead(Bukkit.getOfflinePlayer(known.id()), Component.text(entry.name()), lore);
        };
        return may ? GuiButton.of(item, click -> askRemove(click.viewer(), entry)) : GuiButton.display(item);
    }

    @Override
    GuiItem nothingHere(Player viewer) {
        return GuiItem.of(framework.icons().empty(), text("worldguard.gui.people.none-" + role.key()), nobodyHere(viewer));
    }

    /** Only whoever has the buttons below on the right reads about them. */
    List<Component> nobodyHere(Player viewer) {
        List<Component> lines = new ArrayList<>(gui.texts().lines("worldguard.gui.people.none-" + role.key() + "-lore"));
        if (viewer.hasPermission(WorldGuardPermissions.MEMBERS.value())) {
            lines.addAll(gui.texts().lines("worldguard.gui.people.none-add"));
        }
        return lines;
    }

    @Override
    void controls(GuiRenderContext context) {
        Player viewer = context.viewer();
        Optional<Region> region = gui.regions().find(key);
        if (region.isEmpty()) {
            return;
        }
        context.view().place(GuiLayout.TOOL_LEFT_1, tab(region.get(), Role.OWNER), viewer);
        context.view().place(GuiLayout.TOOL_LEFT_2, tab(region.get(), Role.MEMBER), viewer);
        context.view().place(GuiLayout.TOOL_RIGHT_2, new GuiButton(GuiItem.of(Material.PLAYER_HEAD,
                text("worldguard.gui.people.add-player"), gui.texts().lines("worldguard.gui.people.add-player-lore")),
                WorldGuardPermissions.MEMBERS, click -> askPlayer(click.viewer(), region.get())), viewer);
        context.view().place(GuiLayout.TOOL_RIGHT_3, new GuiButton(GuiItem.of(Material.WHITE_BANNER,
                text("worldguard.gui.people.add-group"), gui.texts().lines("worldguard.gui.people.add-group-lore")),
                WorldGuardPermissions.MEMBERS, click -> askGroup(click.viewer(), region.get())), viewer);
    }

    private GuiButton tab(Region region, Role tab) {
        Component name = text("worldguard.gui.region." + tab.key() + "s", region.people(tab).size());
        return tab == role ? GuiButton.display(GuiItem.glass(GuiGlass.LIME, name, List.of(text("worldguard.gui.people.shown"))))
                : GuiButton.of(GuiItem.glass(GuiGlass.GRAY, name, List.of(text("gui.hint.open"))),
                        click -> new PeoplePage(gui, key, tab).open(click.viewer()));
    }

    // --- Changes ------------------------------------------------------------------------

    private void askPlayer(Player viewer, Region region) {
        GuiTextInput.request(viewer, text("worldguard.gui.people.add-player"), text("worldguard.gui.people.add-player-label"), "",
                text("gui.confirm"), text("gui.cancel"),
                typed -> {
                    String name = typed == null ? "" : typed.trim();
                    if (name.isEmpty()) {
                        this.open(viewer);
                        return;
                    }
                    Consumer<Optional<PlayerRef>> found = GuiActions.ifStillThere(viewer, player -> {
                        if (player.isPresent()) {
                            add(viewer, region, new Person.Known(player.get().id()), player.get().name());
                        } else {
                            viewer.sendMessage(text("command.error.player-not-found", name));
                            this.open(viewer);
                        }
                    });
                    gui.players().find(name).whenComplete((player, error) -> gui.scheduler().runOnMainThread(() -> {
                        if (error != null) {
                            gui.platform().logger().log(Level.WARNING, "Could not look up the player " + name, error);
                        }
                        found.accept(error == null ? player : Optional.empty());
                    }));
                },
                () -> this.open(viewer));
    }

    private void askGroup(Player viewer, Region region) {
        GuiTextInput.request(viewer, text("worldguard.gui.people.add-group"), text("worldguard.gui.people.add-group-label"), "",
                text("gui.confirm"), text("gui.cancel"),
                typed -> {
                    // Written as "g:vip" in WorldGuard's own commands.
                    String name = typed == null ? "" : typed.trim().replaceFirst("^[gG]:", "").toLowerCase(Locale.ROOT);
                    if (name.isEmpty() || name.length() > LONGEST_NAME) {
                        this.open(viewer);
                        return;
                    }
                    add(viewer, region, new Person.Group(name), name);
                },
                () -> this.open(viewer));
    }

    /**
     * On {@code __global__} this asks first: with the first member the whole world is protected, and nobody else can
     * build anywhere outside of a region.
     */
    private void add(Player viewer, Region shown, Person person, String name) {
        gui.lookAgain(viewer, shown, region -> {
            if (!key.global() || region.people() > 0) {
                change(viewer, RegionActionIds.ADD_PERSON, region, person, name);
                return;
            }
            ConfirmationDialog.open(viewer, framework, messages, text("worldguard.gui.people.global-title"),
                    gui.texts().lines("worldguard.gui.people.global-warning", name), ConfirmationDialog.DangerLevel.DANGEROUS,
                    click -> change(viewer, RegionActionIds.ADD_PERSON, region, person, name), click -> this.open(viewer));
        }, () -> this.open(viewer));
    }

    /**
     * For the last one of {@code __global__} it is the other way round than anywhere else: without anybody it protects
     * nothing, so that everybody may build then.
     */
    private void askRemove(Player viewer, Entry.Somebody entry) {
        gui.lookAgain(viewer, entry.region(), region -> {
            boolean opens = key.global() && region.people() == 1 && region.people(role).has(entry.person());
            ConfirmationDialog.open(viewer, framework, messages,
                    opens ? text("worldguard.gui.people.global-open-title")
                            : gui.texts().title(FontWidth.MENU_TITLE, "worldguard.gui.people.remove-title", entry.name()),
                    opens ? gui.texts().lines("worldguard.gui.people.global-open-warning", entry.name())
                            : gui.texts().lines("worldguard.gui.people.remove-" + role.key(), key.id()),
                    opens ? ConfirmationDialog.DangerLevel.DANGEROUS : ConfirmationDialog.DangerLevel.WARNING,
                    click -> change(viewer, RegionActionIds.REMOVE_PERSON, region, entry.person(), entry.name()), GuiClickContext::back);
        }, () -> this.open(viewer));
    }

    private void change(Player viewer, ActionId action, Region region, Person person, String name) {
        gui.run(viewer, action, new PersonInput(region, role, person, name), () -> this.open(viewer));
    }
}
