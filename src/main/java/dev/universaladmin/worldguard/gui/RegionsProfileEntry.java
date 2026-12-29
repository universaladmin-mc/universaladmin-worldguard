package dev.universaladmin.worldguard.gui;

import dev.universaladmin.core.PlayerRef;
import dev.universaladmin.gui.GuiClickContext;
import dev.universaladmin.gui.GuiItem;
import dev.universaladmin.gui.PlayerMenuEntry;
import dev.universaladmin.gui.PlayerMenuGroup;
import dev.universaladmin.permission.PermissionNode;
import dev.universaladmin.worldguard.WorldGuardPermissions;
import dev.universaladmin.worldguard.region.Question;
import dev.universaladmin.worldguard.region.Situation;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** "Regions" on a player's profile: in which region they are and whether they may build there, without a click. */
public final class RegionsProfileEntry implements PlayerMenuEntry {

    private final RegionGui gui;

    public RegionsProfileEntry(RegionGui gui) {
        this.gui = gui;
    }

    @Override
    public String id() {
        return "worldguard:regions";
    }

    @Override
    public int order() {
        return 60;
    }

    @Override
    public PlayerMenuGroup group() {
        return PlayerMenuGroup.VIEW;
    }

    @Override
    public PermissionNode permission() {
        return WorldGuardPermissions.VIEW;
    }

    @Override
    public GuiItem icon(Player viewer, PlayerRef target) {
        Optional<Situation> now = gui.situations().now(target.id(), viewer);
        if (now.isEmpty()) {
            return GuiItem.of(Material.OAK_FENCE, gui.texts().text("worldguard.gui.profile.offline"), gui.texts().lines("worldguard.gui.profile.offline-lore"));
        }
        Situation situation = now.get();
        Component name = switch (situation.world()) {
            case OFF -> gui.texts().text("worldguard.gui.profile.world-off");
            case BROKEN -> gui.texts().text("worldguard.gui.profile.world-broken");
            case ON -> situation.regions().isEmpty() ? gui.texts().text("worldguard.gui.profile.none")
                    : gui.texts().text("worldguard.gui.profile.region", situation.regions().getFirst().id());
        };
        List<Component> lore = new ArrayList<>();
        if (situation.regions().size() > 1) {
            lore.add(gui.texts().text("worldguard.gui.profile.more", situation.regions().size() - 1));
        }
        for (Question question : List.of(Question.PLACE, Question.OPEN, Question.FIGHT)) {
            lore.add(gui.texts().verdict(situation, question));
        }
        lore.add(gui.texts().text("worldguard.gui.profile.click"));
        return GuiItem.of(Material.OAK_FENCE, name, lore);
    }

    @Override
    public void onClick(GuiClickContext context, PlayerRef target) {
        context.open(new PlayerRegionsPage(gui, target));
    }
}
