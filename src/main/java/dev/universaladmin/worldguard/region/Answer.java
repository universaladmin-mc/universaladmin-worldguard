package dev.universaladmin.worldguard.region;

import java.util.Locale;

/**
 * WorldGuard's answer to a {@link Question}, and what made it answer that.
 *
 * @param region the region that decides, {@code null} if none does
 * @param flag   the flag that decides on that region, {@code null} if membership does
 * @param group  whom that flag counts for, {@code null} for its usual group
 */
public record Answer(Question question, boolean allowed, Basis basis, String region, String flag, String group) {

    public enum Basis {
        FLAG,
        OWNER,
        MEMBER,
        STRANGER,
        /** No region here protects anything. */
        NOTHING_HERE,
        WORLD_OFF,
        WORLD_BROKEN;

        public String key() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    public static Answer of(Question question, boolean allowed, Basis basis) {
        return new Answer(question, allowed, basis, null, null, null);
    }
}
