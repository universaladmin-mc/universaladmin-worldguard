package dev.universaladmin.worldguard.region;

import java.util.List;

/**
 * Somebody at a place: which regions are there and what WorldGuard lets them do.
 *
 * @param bypass  whether they have WorldGuard's bypass permission; {@code null} if nobody can say, because they are offline
 * @param regions highest priority first, with the regions these inherit from, without {@code __global__}
 */
public record Situation(Place place, RegionWorld.State world, Boolean bypass, List<Here> regions, List<Answer> answers) {

    /**
     * A region at that place.
     *
     * @param covers whether the place is in the region itself; otherwise it is here as the parent of one
     */
    public record Here(String id, int priority, Role role, boolean covers) {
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
