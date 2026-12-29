package dev.universaladmin.worldguard.region;

import java.util.List;
import java.util.Set;

/**
 * A flag that exists on this server, WorldGuard's own or another plugin's.
 *
 * @param choices    the values to choose from, empty if there are too many or any text is possible
 * @param usualGroup whom it counts for unless somebody says otherwise, {@code null} if it does not know groups
 */
public record FlagInfo(String name, Type type, List<String> choices, String usualGroup) {

    /** Whom a flag can count for, in WorldGuard's own words. */
    public static final List<String> GROUPS = List.of("all", "members", "owners", "non_members", "non_owners", "none");

    /**
     * What membership is for. WorldGuard itself warns whoever sets one of these: it lets strangers in or locks the
     * owners out sooner than people expect.
     */
    private static final Set<String> INSTEAD_OF_MEMBERS = Set.of("build", "block-break", "block-place", "passthrough");

    public enum Type {
        /** allow or deny. */
        STATE,
        /** true or false. */
        BOOLEAN,
        /** One of {@link FlagInfo#choices}. */
        CHOICE,
        NUMBER,
        TEXT,
        /** Several values, separated by commas. */
        SET,
        LOCATION,
        /** Something else that takes a text. */
        OTHER,
        /** The plugin that brought this flag is not there: WorldGuard keeps the value and nobody can change it. */
        ORPHANED
    }

    public boolean replacesMembers() {
        return INSTEAD_OF_MEMBERS.contains(name);
    }
}
