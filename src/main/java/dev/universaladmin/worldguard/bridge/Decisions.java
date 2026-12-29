package dev.universaladmin.worldguard.bridge;

import com.sk89q.worldguard.domains.Association;
import com.sk89q.worldguard.protection.FlagValueCalculator;
import com.sk89q.worldguard.protection.FlagValueCalculator.Result;
import com.sk89q.worldguard.protection.RegionResultSet;
import com.sk89q.worldguard.protection.association.RegionAssociable;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.RegionGroup;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.regions.GlobalProtectedRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import dev.universaladmin.worldguard.region.Answer;
import dev.universaladmin.worldguard.region.Question;
import dev.universaladmin.worldguard.region.Role;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Finds out which region and which flag are behind an answer of WorldGuard - by asking WorldGuard, not by knowing its
 * rules: it gets the same question with none of the regions, with the first, with the first two and so on, in the
 * order it goes through them itself. The region with which the answer changed for the last time is the one that
 * decides. If it never changes, it is {@code __global__} or nobody.
 */
final class Decisions {

    /** In WorldGuard's order: highest priority first, a region before the one it inherits from. */
    private final List<ProtectedRegion> regions;
    private final ProtectedRegion global;
    private final RegionAssociable subject;

    Decisions(Iterable<ProtectedRegion> regions, ProtectedRegion global, RegionAssociable subject) {
        List<ProtectedRegion> sorted = new ArrayList<>();
        regions.forEach(sorted::add);
        this.regions = List.copyOf(sorted);
        this.global = global;
        this.subject = subject;
    }

    /**
     * @param allowed WorldGuard's answer
     * @param flags   the flags WorldGuard looked at for it, besides {@code build}
     */
    Answer explain(Question question, boolean allowed, StateFlag... flags) {
        StateFlag.State wanted = allowed ? StateFlag.State.ALLOW : StateFlag.State.DENY;
        for (StateFlag flag : flags) {
            if (all().queryState(subject, flag) == wanted) {
                ProtectedRegion decides = byValue(flag, wanted);
                if (decides != null) {
                    return byFlag(question, allowed, decides, flag);
                }
            }
        }
        return allowed ? allowedToBuild(question) : forbiddenToBuild(question);
    }

    private Answer forbiddenToBuild(Question question) {
        if (all().queryState(subject, Flags.BUILD) == StateFlag.State.DENY) {
            return byFlag(question, false, byValue(Flags.BUILD, StateFlag.State.DENY), Flags.BUILD);
        }
        ProtectedRegion decides = membership(regions) == Result.FAIL ? lastChange(this::membership) : global;
        return new Answer(question, false, Answer.Basis.STRANGER, decides.getId(), null, null);
    }

    private Answer allowedToBuild(Question question) {
        ProtectedRegion decides = null;
        if (membership(regions) == Result.SUCCESS) {
            decides = lastChange(this::membership);
        } else {
            for (ProtectedRegion region : regions) {
                if (value(region, Flags.BUILD) == StateFlag.State.ALLOW) {
                    return byFlag(question, true, region, Flags.BUILD);
                }
            }
            if (global != null && membership(List.of(global)) == Result.SUCCESS) {
                decides = global;
            }
        }
        if (decides == null) {
            return Answer.of(question, true, Answer.Basis.NOTHING_HERE);
        }
        return new Answer(question, true, role(decides, subject) == Role.OWNER ? Answer.Basis.OWNER : Answer.Basis.MEMBER,
                decides.getId(), null, null);
    }

    static Role role(ProtectedRegion region, RegionAssociable subject) {
        return switch (subject.getAssociation(List.of(region))) {
            case OWNER -> Role.OWNER;
            case MEMBER -> Role.MEMBER;
            case NON_MEMBER -> Role.NONE;
        };
    }

    /** Whether somebody with this {@code role} in a region could be more by a group that belongs to it. */
    static boolean moreByGroup(ProtectedRegion region, Role role) {
        for (ProtectedRegion current = region; current != null && role != Role.OWNER; current = current.getParent()) {
            if (!current.getOwners().getGroups().isEmpty() || role == Role.NONE && !current.getMembers().getGroups().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private Answer byFlag(Question question, boolean allowed, ProtectedRegion decides, StateFlag flag) {
        ProtectedRegion source = source(decides, flag);
        return new Answer(question, allowed, Answer.Basis.FLAG, source.getId(), flag.getName(), group(source, flag));
    }

    /**
     * The region whose value for {@code flag} counts, {@code null} if the flag has none here. Below the regions lies a
     * world that says the opposite: without it nobody would notice a region that says what counts anyway.
     */
    private ProtectedRegion byValue(StateFlag flag, StateFlag.State wanted) {
        ProtectedRegion opposite = new GlobalProtectedRegion(ProtectedRegion.GLOBAL_REGION);
        opposite.setFlag(flag, wanted == StateFlag.State.ALLOW ? StateFlag.State.DENY : StateFlag.State.ALLOW);
        ProtectedRegion decides = lastChange(here -> asked(here, opposite).queryState(subject, flag));
        if (decides != null && value(decides, flag) == wanted) {
            return decides;
        }
        return global != null && value(global, flag) == wanted ? global : null;
    }

    private StateFlag.State value(ProtectedRegion region, StateFlag flag) {
        return FlagValueCalculator.getEffectiveFlagOf(region, flag, subject);
    }

    private Result membership(List<ProtectedRegion> regions) {
        return new FlagValueCalculator(regions, null).getMembership(subject);
    }

    /** The region with which {@code answer} changed for the last time, {@code null} if it is the same as without any. */
    private ProtectedRegion lastChange(Function<List<ProtectedRegion>, Object> answer) {
        Object without = answer.apply(List.of());
        Object before = without;
        ProtectedRegion last = null;
        for (int count = 1; count <= regions.size(); count++) {
            Object now = answer.apply(regions.subList(0, count));
            if (now != before) {
                last = regions.get(count - 1);
                before = now;
            }
        }
        return before == without ? null : last;
    }

    private RegionResultSet all() {
        return asked(regions, global);
    }

    private static RegionResultSet asked(List<ProtectedRegion> regions, ProtectedRegion global) {
        return new RegionResultSet(regions, global, true);
    }

    /**
     * Where the value of a flag on {@code region} is really set: there, or on one of the regions it inherits from.
     */
    private ProtectedRegion source(ProtectedRegion region, Flag<?> flag) {
        List<ProtectedRegion> seen = new ArrayList<>();
        for (ProtectedRegion current = region; current != null; current = current.getParent()) {
            seen.add(current);
            if (current.getFlag(flag) != null && countsFor(current, flag, subject.getAssociation(seen))) {
                return current;
            }
        }
        return region;
    }

    private static boolean countsFor(ProtectedRegion region, Flag<?> flag, Association association) {
        if (flag.getRegionGroupFlag() == null) {
            return true;
        }
        RegionGroup group = region.getFlag(flag.getRegionGroupFlag());
        return (group == null ? flag.getRegionGroupFlag().getDefault() : group).contains(association);
    }

    /** Whom the flag counts for on that region, {@code null} for its usual group. */
    static String group(ProtectedRegion region, Flag<?> flag) {
        if (flag.getRegionGroupFlag() == null) {
            return null;
        }
        RegionGroup group = region.getFlag(flag.getRegionGroupFlag());
        return group == null || group == flag.getRegionGroupFlag().getDefault() ? null : group.name().toLowerCase(Locale.ROOT);
    }
}
