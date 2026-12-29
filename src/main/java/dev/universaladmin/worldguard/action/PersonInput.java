package dev.universaladmin.worldguard.action;

import dev.universaladmin.worldguard.region.Person;
import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import dev.universaladmin.worldguard.region.Role;

/**
 * @param shown the region as staff saw it
 * @param role  owner or member
 * @param name  how {@code person} is called in texts
 */
public record PersonInput(Region shown, Role role, Person person, String name) {

    public PersonInput {
        if (role == Role.NONE) {
            throw new IllegalArgumentException("Owner or member");
        }
    }

    public RegionKey region() {
        return shown.key();
    }
}
