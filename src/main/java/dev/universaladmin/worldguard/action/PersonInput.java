package dev.universaladmin.worldguard.action;

import dev.universaladmin.worldguard.region.Person;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Role;

/**
 * @param role owner or member
 * @param name how {@code person} is called in texts
 */
public record PersonInput(RegionKey region, Role role, Person person, String name) {

    public PersonInput {
        if (role == Role.NONE) {
            throw new IllegalArgumentException("Owner or member");
        }
    }
}
