package dev.universaladmin.worldguard.region;

import java.util.List;

/**
 * Somebody at a place: which regions are there and what WorldGuard lets them do.
 *
 * @param here          whether they are at the place now; otherwise it is where they left
 * @param bypass        whether they have WorldGuard's bypass permission; {@code null} if nobody can say, because they are offline
 * @param groupsUnknown whether a group belongs to a region that counts here and nobody can say if they are in it, because
 *                      they are offline
 * @param regions       highest priority first, with the regions these inherit from, without {@code __global__}
 */
public record Situation(Place place, boolean here, RegionWorld.State world, Boolean bypass, boolean groupsUnknown,
                        List<Here> regions, List<Answer> answers) {

    /**
     * A region at that place.
     *
     * @param covers        whether the place is in the region itself; otherwise it is here as the parent of one
     * @param groupsUnknown whether they could be more than {@code role} by a group, see {@link Situation#groupsUnknown}
     */
    public record Here(String id, int priority, Role role, boolean covers, boolean groupsUnknown) {
    }

    public Answer answer(Question question) {
        return answers.stream().filter(answer -> answer.question() == question).findFirst().orElseThrow();
    }

    /** What really happens: the regions' answer, or the bypass. */
    public boolean may(Question question) {
        return answer(question).allowed() || overruled(question);
    }

    /** The regions say no and the bypass permission says yes. */
    public boolean overruled(Question question) {
        return !answer(question).allowed() && question.bypassCounts() && Boolean.TRUE.equals(bypass);
    }
}
