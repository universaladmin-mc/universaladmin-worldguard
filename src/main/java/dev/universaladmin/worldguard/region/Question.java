package dev.universaladmin.worldguard.region;

import java.util.Locale;

/** What staff want to know about somebody at a place. */
public enum Question {
    BREAK,
    PLACE,
    /** Chests, barrels, furnaces and other containers. */
    OPEN,
    /** Doors, buttons and levers. */
    USE,
    /** Attacking another player. */
    FIGHT;

    /** WorldGuard's bypass permission counts for everything but fighting. */
    public boolean bypassCounts() {
        return this != FIGHT;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
