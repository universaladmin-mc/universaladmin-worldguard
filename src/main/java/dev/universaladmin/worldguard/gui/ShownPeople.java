package dev.universaladmin.worldguard.gui;

import dev.universaladmin.status.Nicks;
import dev.universaladmin.worldguard.region.People;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.entity.Player;

/**
 * The owners or members of a region as a viewer may read them. Whoever wears a nick right now is only counted for those
 * who may not look behind it: coming from the regions of the nick, their own name would say who that is - and the nick
 * in its place would say it to everybody who knows whose region it is.
 *
 * @param named       those who are called by their name
 * @param behindNicks how many more there are
 */
record ShownPeople(People named, int behindNicks) {

    /** @param nicks every nick that is worn right now */
    static ShownPeople of(People people, Player viewer, List<Nicks.Nick> nicks) {
        if (nicks.isEmpty() || viewer.hasPermission(Nicks.SEE_REAL_NAME.value())) {
            return new ShownPeople(people, 0);
        }
        Set<UUID> players = new HashSet<>(people.players());
        Set<String> names = new HashSet<>(people.names());
        for (Nicks.Nick nick : nicks) {
            if (!nick.playerId().equals(viewer.getUniqueId()) && !nick.name().equalsIgnoreCase(nick.realName())) {
                players.remove(nick.playerId());
                names.removeIf(nick.realName()::equalsIgnoreCase);
            }
        }
        People named = new People(players, names, people.groups());
        return new ShownPeople(named, people.size() - named.size());
    }
}
