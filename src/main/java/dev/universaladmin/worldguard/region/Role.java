package dev.universaladmin.worldguard.region;

import java.util.Locale;

/** What somebody is in a region. WorldGuard counts the owners and members of its parents as well. */
public enum Role {
    OWNER,
    MEMBER,
    NONE;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
