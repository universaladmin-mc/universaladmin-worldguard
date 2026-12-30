package dev.universaladmin.worldguard.gui;

import dev.universaladmin.gui.GuiButton;
import dev.universaladmin.gui.GuiItem;
import dev.universaladmin.gui.GuiLayout;
import dev.universaladmin.gui.GuiPageId;
import dev.universaladmin.gui.GuiRenderContext;
import dev.universaladmin.gui.GuiTextInput;
import dev.universaladmin.worldguard.WorldGuardPermissions;
import dev.universaladmin.worldguard.region.FlagInfo;
import dev.universaladmin.worldguard.region.FlagValue;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Every flag there is and what it is on a region - what is set there first. */
final class FlagListPage extends PagedPage<FlagInfo> {

    static final GuiPageId ID = GuiPageId.of("worldguard", "flags");

    private final RegionKey key;
    private final String query;

    FlagListPage(RegionGui gui, RegionKey key, String query) {
        super(ID, gui);
        this.key = key;
        this.query = query;
    }

    @Override
    Component heading(int width) {
        return gui.texts().title(width, "worldguard.gui.flags.title", key.id());
    }

    @Override
    CompletableFuture<List<FlagInfo>> load(Player viewer) {
        Optional<Region> region = gui.regions().find(key);
        if (region.isEmpty()) {
            return CompletableFuture.completedFuture(List.of());
        }
        String wanted = query.toLowerCase(Locale.ROOT);
        return CompletableFuture.completedFuture(gui.regions().flags().stream()
                .filter(flag -> flag.name().contains(wanted))
                .sorted(Comparator.comparing((FlagInfo flag) -> !region.get().flags().containsKey(flag.name())).thenComparing(FlagInfo::name))
                .toList());
    }

    @Override
    GuiButton entry(Player viewer, FlagInfo flag) {
        return gui.regions().find(key).map(region -> button(gui, viewer, region, flag, () -> this.open(viewer)))
                .orElseGet(() -> gui.refused(null, Material.PAPER, Component.text(flag.name()), "worldguard.gui.regions.gone"));
    }

    @Override
    GuiItem nothingHere(Player viewer) {
        return GuiItem.of(framework.icons().empty(), text("worldguard.gui.flags.none", query));
    }

    @Override
    void controls(GuiRenderContext context) {
        if (!query.isEmpty()) {
            context.view().place(GuiLayout.TOOL_RIGHT_2, GuiButton.of(
                    GuiItem.of(Material.BARRIER, text("worldguard.gui.regions.end-search")),
                    click -> new FlagListPage(gui, key, "").open(click.viewer())), context.viewer());
        }
        List<Component> lore = query.isEmpty() ? List.of() : List.of(text("worldguard.gui.regions.searching", query));
        context.view().place(GuiLayout.TOOL_RIGHT_3, GuiButton.of(GuiItem.of(Material.OAK_SIGN, text("worldguard.gui.flags.search"), lore),
                click -> GuiTextInput.request(click.viewer(), text("worldguard.gui.flags.search"), text("worldguard.gui.flags.search-label"),
                        query, text("gui.search.submit"), text("gui.cancel"),
                        typed -> new FlagListPage(gui, key, typed == null ? "" : typed.trim()).open(click.viewer()),
                        () -> this.open(click.viewer()))), context.viewer());
    }

    /** A flag of a region as a button: its value, where that comes from, what the flag is for - and the form to change it. */
    static GuiButton button(RegionGui gui, Player viewer, Region region, FlagInfo flag, Runnable afterwards) {
        FlagValue value = region.flags().get(flag.name());
        Component name;
        List<Component> lore = new ArrayList<>(gui.texts().linesIfAny("worldguard.flag.help." + flag.name()));
        if (value != null) {
            name = gui.texts().text("worldguard.gui.flags.set", flag.name()).append(gui.texts().value(value));
            if (value.group() != null) {
                lore.add(gui.texts().text("worldguard.gui.flags.group", gui.texts().part("worldguard.group." + value.group())));
            }
        } else {
            Inherited inherited = inherited(gui, region, flag.name());
            name = inherited == null ? gui.texts().text("worldguard.gui.flags.not-set", flag.name())
                    : gui.texts().text("worldguard.gui.flags.inherited", flag.name()).append(gui.texts().value(inherited.value()));
            if (inherited != null) {
                lore.add(gui.texts().text("worldguard.gui.flags.from-parent", inherited.region()));
            }
        }
        if (flag.type() == FlagInfo.Type.ORPHANED) {
            lore.addAll(gui.texts().lines("worldguard.gui.flags.orphaned"));
            return GuiButton.display(GuiItem.of(Material.PAPER, name, lore));
        }
        if (!viewer.hasPermission(WorldGuardPermissions.FLAGS.value())) {
            return GuiButton.display(GuiItem.of(icon(flag, value), name, lore));
        }
        lore.add(gui.texts().text("worldguard.gui.click-to-change"));
        return new GuiButton(GuiItem.of(icon(flag, value), name, lore), WorldGuardPermissions.FLAGS,
                click -> gui.lookAgain(click.viewer(), region,
                        now -> FlagForm.open(gui, click.viewer(), now, flag, afterwards), afterwards));
    }

    /** Lime and red dye for what is allowed and denied, a sign of its own for other values, grey for nothing. */
    private static Material icon(FlagInfo flag, FlagValue value) {
        if (value == null) {
            return Material.GRAY_DYE;
        }
        return switch (value.text()) {
            case "allow", "true" -> Material.LIME_DYE;
            case "deny", "false" -> Material.RED_DYE;
            default -> switch (flag.type()) {
                case NUMBER -> Material.COMPARATOR;
                case LOCATION -> Material.COMPASS;
                case SET -> Material.BUNDLE;
                case ORPHANED -> Material.PAPER;
                default -> Material.WRITABLE_BOOK;
            };
        };
    }

    private record Inherited(String region, FlagValue value) {
    }

    /** What the flag is on the closest region above this one that has it, or {@code null}. */
    private static Inherited inherited(RegionGui gui, Region region, String flag) {
        Set<String> seen = new HashSet<>();
        for (Region above = parent(gui, region); above != null && seen.add(above.key().id()); above = parent(gui, above)) {
            FlagValue value = above.flags().get(flag);
            if (value != null) {
                return new Inherited(above.key().id(), value);
            }
        }
        return null;
    }

    private static Region parent(RegionGui gui, Region region) {
        return region.parent() == null ? null : gui.regions().find(new RegionKey(region.key().world(), region.parent())).orElse(null);
    }
}
