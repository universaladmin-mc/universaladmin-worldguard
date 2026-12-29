package dev.universaladmin.worldguard.region;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The owners or the members of a region.
 *
 * @param players everybody WorldGuard knows by their id
 * @param names   entries from old versions, by name
 * @param groups  permission groups
 */
public record People(Set<UUID> players, Set<String> names, Set<String> groups) {

    public static final People NOBODY = new People(Set.of(), Set.of(), Set.of());

    public People {
        players = Set.copyOf(players);
        names = Set.copyOf(names);
        groups = Set.copyOf(groups);
    }

    public int size() {
        return players.size() + names.size() + groups.size();
    }

    public boolean has(Person person) {
        return switch (person) {
            case Person.Known known -> players.contains(known.id());
            case Person.Named named -> names.contains(named.name());
            case Person.Group group -> groups.contains(group.name());
        };
    }

    public List<Person> all() {
        List<Person> all = new ArrayList<>(size());
        groups.stream().sorted().forEach(group -> all.add(new Person.Group(group)));
        names.stream().sorted().forEach(name -> all.add(new Person.Named(name)));
        players.forEach(id -> all.add(new Person.Known(id)));
        return all;
    }
}
