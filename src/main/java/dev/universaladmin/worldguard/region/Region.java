package dev.universaladmin.worldguard.region;

import java.util.Map;

/**
 * A region as it is at this moment.
 *
 * @param min       the lowest corner of the box around it, {@code null} for a region without a place ({@link Shape#NONE})
 * @param parent    the id of the region it inherits from, or {@code null}
 * @param flags     what is set on the region itself, by the name of the flag; without what it inherits
 * @param temporary made by another plugin and never saved
 */
public record Region(RegionKey key, Shape shape, Point min, Point max, int priority, String parent, People owners, People members,
                     Map<String, FlagValue> flags, boolean temporary) {

    public enum Shape {
        CUBOID,
        POLYGON,
        /** {@code __global__}, and regions that only pass their flags on to others. */
        NONE
    }

    public record Point(int x, int y, int z) {

        @Override
        public String toString() {
            return x + ", " + y + ", " + z;
        }
    }

    public People people(Role role) {
        return role == Role.OWNER ? owners : members;
    }

    /** Its size in blocks, e.g. {@code 16 × 384 × 16}; for a polygon the box around it. */
    public String size() {
        return min == null ? "" : length(min.x, max.x) + " × " + length(min.y, max.y) + " × " + length(min.z, max.z);
    }

    private static long length(int from, int to) {
        return (long) to - from + 1;
    }
}
