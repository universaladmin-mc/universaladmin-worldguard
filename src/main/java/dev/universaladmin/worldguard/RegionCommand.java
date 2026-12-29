package dev.universaladmin.worldguard;

import dev.universaladmin.command.Arguments;
import dev.universaladmin.command.BaseAdminCommand;
import dev.universaladmin.command.CommandInvocation;
import dev.universaladmin.core.PlayerNames;
import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.localization.LocaleScope;
import dev.universaladmin.localization.MessageKey;
import dev.universaladmin.worldguard.action.RegionActionIds;
import dev.universaladmin.worldguard.gui.RegionGui;
import dev.universaladmin.worldguard.gui.RegionPage;
import dev.universaladmin.worldguard.gui.WorldListPage;
import dev.universaladmin.worldguard.region.Question;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.RegionWorld;
import dev.universaladmin.worldguard.region.Regions;
import dev.universaladmin.worldguard.region.Role;
import dev.universaladmin.worldguard.region.Situation;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * {@code /admin region} opens the menu, {@code /admin region here [player]} says who may do what there and why,
 * {@code /admin region <region> [world]} shows one region and {@code /admin region tp <region> [world]} goes there.
 */
final class RegionCommand extends BaseAdminCommand {

    private static final String HERE = "here";
    private static final String TELEPORT = "tp";
    /** More than the chat line can show at once, and few enough to send with every key somebody presses. */
    private static final int MOST_COMPLETIONS = 60;

    private final RegionGui gui;

    RegionCommand(RegionGui gui) {
        super("region", WorldGuardPermissions.VIEW, MessageKey.of("worldguard.command.region.usage"),
                MessageKey.of("worldguard.command.region.description"));
        this.gui = gui;
        aliases("regions");
    }

    @Override
    public void execute(CommandInvocation invocation) {
        if (invocation.argCount() == 0) {
            invocation.player().ifPresentOrElse(player -> new WorldListPage(gui).open(player), () -> worlds(invocation));
            return;
        }
        String first = invocation.args().getFirst().toLowerCase(Locale.ROOT);
        if (first.equals(HERE)) {
            here(invocation);
        } else if (!first.equals(TELEPORT)) {
            region(invocation, 0).ifPresent(key -> invocation.player().ifPresentOrElse(
                    player -> new RegionPage(gui, key).open(player), () -> describe(invocation, key)));
        } else if (invocation.argCount() < 2) {
            invocation.usage(this);
        } else {
            region(invocation, 1).ifPresent(key -> invocation.run(RegionActionIds.TELEPORT, key));
        }
    }

    // --- Which region ---------------------------------------------------------------------

    /** The region that the argument at {@code index} names, in the world after it or in the one that has it. */
    private Optional<RegionKey> region(CommandInvocation invocation, int index) {
        String id = invocation.args().get(index).toLowerCase(Locale.ROOT);
        String world = invocation.joinArgs(index + 1);
        List<String> worlds;
        if (!world.isEmpty()) {
            Optional<RegionWorld> named = gui.regions().worlds().stream().filter(known -> known.name().equalsIgnoreCase(world)).findFirst();
            if (named.isEmpty()) {
                invocation.reply("command.error.world-not-found", world);
                return Optional.empty();
            }
            worlds = List.of(named.get().name());
        } else {
            worlds = worlds(invocation, id);
        }
        List<RegionKey> found = worlds.stream().map(name -> new RegionKey(name, id)).filter(gui.regions()::exists).toList();
        if (found.isEmpty()) {
            if (world.isEmpty()) {
                invocation.reply("worldguard.command.no-region", id);
            } else {
                invocation.reply("worldguard.error.no-region", id, worlds.getFirst());
            }
            return Optional.empty();
        }
        if (found.size() > 1) {
            invocation.reply("worldguard.command.several-worlds", id, found.stream().map(RegionKey::world).collect(Collectors.joining(", ")));
            return Optional.empty();
        }
        return Optional.of(found.getFirst());
    }

    /** Where to look when no world is named: where the player is, if it is there, and everywhere else otherwise. */
    private List<String> worlds(CommandInvocation invocation, String id) {
        Optional<String> own = invocation.player().map(player -> player.getWorld().getName());
        if (own.isPresent() && gui.regions().exists(new RegionKey(own.get(), id))) {
            return List.of(own.get());
        }
        return gui.regions().worlds().stream().map(RegionWorld::name).toList();
    }

    // --- Answers in the chat -----------------------------------------------------------------

    private void worlds(CommandInvocation invocation) {
        List<RegionWorld> worlds = gui.regions().worlds();
        invocation.line("worldguard.command.worlds.header", worlds.size());
        for (RegionWorld world : worlds) {
            invocation.line("worldguard.command.worlds." + world.state().name().toLowerCase(Locale.ROOT), world.name(), world.regions());
        }
    }

    private void here(CommandInvocation invocation) {
        if (invocation.argCount() < 2) {
            invocation.player().ifPresentOrElse(
                    player -> answer(invocation, new PlayerRef(player.getUniqueId(), PlayerNames.real(player))),
                    () -> invocation.usage(this));
            return;
        }
        invocation.withPlayer(1, target -> {
            Player online = Bukkit.getPlayer(target.id());
            if (online != null && invocation.sender() instanceof Player viewer && !viewer.canSee(online)) {
                invocation.reply("command.error.player-not-online", invocation.args().get(1));
                return;
            }
            answer(invocation, target);
        });
    }

    private void answer(CommandInvocation invocation, PlayerRef player) {
        gui.situations().of(player.id()).whenComplete((situation, error) -> invocation.environment().scheduler().runOnMainThread(() -> {
            if (error != null) {
                invocation.environment().logger().log(Level.WARNING, "Could not look up the regions around " + player.name(), error);
                invocation.reply("command.error.internal");
            } else if (situation.isEmpty()) {
                invocation.reply("worldguard.gui.player.nowhere", player.name());
            } else {
                LocaleScope.run(invocation.locale(), () -> answer(invocation, player, situation.get()));
            }
        }));
    }

    private void answer(CommandInvocation invocation, PlayerRef player, Situation situation) {
        RegionTexts texts = new RegionTexts(invocation.messages());
        invocation.line(Bukkit.getPlayer(player.id()) != null ? "worldguard.command.here.now" : "worldguard.command.here.last",
                player.name(), situation.place().block(), situation.place().world());
        if (situation.world() == RegionWorld.State.ON && situation.regions().isEmpty()) {
            invocation.line("worldguard.command.here.none");
        }
        for (Situation.Here region : situation.regions()) {
            invocation.line("worldguard.command.here.region", region.id(), Integer.toString(region.priority()), texts.role(region.role()));
        }
        for (Question question : Question.values()) {
            invocation.send(texts.verdict(situation, question).append(
                    texts.text("worldguard.command.here.because", texts.reasonPart(situation, question))));
        }
    }

    /** The region as text, for the console. */
    private void describe(CommandInvocation invocation, RegionKey key) {
        Optional<Region> found = gui.regions().find(key);
        if (found.isEmpty()) {
            invocation.reply("worldguard.error.no-region", key.id(), key.world());
            return;
        }
        Region region = found.get();
        List<UUID> ids = Stream.concat(region.owners().players().stream(), region.members().players().stream()).distinct().toList();
        gui.players().names(ids).whenComplete((names, error) -> invocation.environment().scheduler().runOnMainThread(
                () -> describe(invocation, region, error == null ? names : Map.of())));
    }

    private void describe(CommandInvocation invocation, Region region, Map<UUID, String> names) {
        RegionTexts texts = new RegionTexts(invocation.messages());
        invocation.line("worldguard.command.info.header", region.key().id(), region.key().world());
        invocation.send(texts.size(region));
        if (region.min() != null) {
            invocation.line("worldguard.command.info.place", region.min().toString(), region.max().toString());
            invocation.line("worldguard.gui.regions.priority", Integer.toString(region.priority()));
        }
        if (region.parent() != null) {
            invocation.line("worldguard.gui.regions.parent", region.parent());
        }
        for (Role role : List.of(Role.OWNER, Role.MEMBER)) {
            List<String> people = new ArrayList<>(region.people(role).groups().stream().map(group -> "g:" + group).toList());
            people.addAll(region.people(role).names());
            region.people(role).players().forEach(id -> people.add(names.getOrDefault(id, id.toString())));
            people.sort(String.CASE_INSENSITIVE_ORDER);
            invocation.line("worldguard.command.info." + role.key() + "s", people.isEmpty() ? "-" : String.join(", ", people));
        }
        invocation.line("worldguard.command.info.flags", region.flags().isEmpty() ? "-" : region.flags().entrySet().stream()
                .map(flag -> flag.getKey() + "=" + flag.getValue()).collect(Collectors.joining(", ")));
    }

    // --- Tab completion ---------------------------------------------------------------------------

    @Override
    public List<String> complete(CommandInvocation invocation) {
        String typed = invocation.currentArg();
        if (invocation.argCount() <= 1) {
            List<String> options = new ArrayList<>(List.of(HERE, TELEPORT));
            options.addAll(regions(invocation, typed));
            return options;
        }
        String first = invocation.args().getFirst().toLowerCase(Locale.ROOT);
        if (first.equals(HERE)) {
            return invocation.argCount() == 2 ? Arguments.visiblePlayerNames(invocation.sender()) : List.of();
        }
        boolean teleport = first.equals(TELEPORT);
        if (teleport && invocation.argCount() == 2) {
            return regions(invocation, typed);
        }
        int region = teleport ? 1 : 0;
        return invocation.argCount() == region + 2 ? worldsWith(invocation.args().get(region).toLowerCase(Locale.ROOT)) : List.of();
    }

    /** From the player's world; on the console from all of them. */
    private List<String> regions(CommandInvocation invocation, String typed) {
        List<String> worlds = invocation.player().map(player -> List.of(player.getWorld().getName()))
                .orElseGet(() -> gui.regions().worlds().stream().map(RegionWorld::name).toList());
        List<String> ids = new ArrayList<>();
        for (String world : worlds) {
            ids.addAll(gui.index().complete(world, typed, MOST_COMPLETIONS - ids.size()));
        }
        ids.add(RegionKey.GLOBAL);
        return ids.stream().distinct().toList();
    }

    private List<String> worldsWith(String id) {
        Regions regions = gui.regions();
        return regions.worlds().stream().map(RegionWorld::name).filter(world -> regions.exists(new RegionKey(world, id))).toList();
    }
}
