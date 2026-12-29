package dev.universaladmin.worldguard.region;

import java.util.UUID;

/** One entry in the owners or members of a region. */
public sealed interface Person {

    record Known(UUID id) implements Person {
    }

    /** A player from the time when WorldGuard saved names. */
    record Named(String name) implements Person {
    }

    /** A permission group, e.g. from LuckPerms. */
    record Group(String name) implements Person {
    }
}
