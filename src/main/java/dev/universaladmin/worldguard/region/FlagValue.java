package dev.universaladmin.worldguard.region;

/**
 * The value of a flag on a region.
 *
 * @param text  as WorldGuard takes it as input
 * @param group whom it counts for, {@code null} if it is the flag's usual group ({@link FlagInfo#usualGroup()})
 */
public record FlagValue(String text, String group) {

    /** One line for the audit log, e.g. {@code deny (non_members)}. */
    @Override
    public String toString() {
        return group == null ? text : text + " (" + group + ")";
    }
}
