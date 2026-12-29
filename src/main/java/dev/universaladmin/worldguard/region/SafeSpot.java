package dev.universaladmin.worldguard.region;

import dev.universaladmin.worldguard.region.Region.Point;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Finds a place in a region where somebody can stand: solid ground, room for a player, nothing that hurts. It looks in
 * a few columns only, from the middle outwards - a region can be a whole island, and every column is a chunk to load.
 */
public final class SafeSpot {

    /** What the search has to know about blocks; the chunk of a column is loaded when it is asked about. */
    public interface Blocks {

        /** Whether somebody can stand on it without being hurt. */
        boolean carries(int x, int y, int z);

        /** Whether a player fits in and is not hurt. */
        boolean free(int x, int y, int z);
    }

    private SafeSpot() {
    }

    /** Where to look: the middle, then half way and nearly all the way to the edges. */
    public static List<Point> columns(Point min, Point max) {
        int x = middle(min.x(), max.x());
        int z = middle(min.z(), max.z());
        List<Point> columns = new ArrayList<>();
        columns.add(new Point(x, 0, z));
        for (int part = 4; part >= 2; part -= 2) {
            int dx = (int) (((long) max.x() - min.x()) / part);
            int dz = (int) (((long) max.z() - min.z()) / part);
            for (int stepX = -1; stepX <= 1; stepX++) {
                for (int stepZ = -1; stepZ <= 1; stepZ++) {
                    Point column = new Point(clamp(x + stepX * dx, min.x(), max.x()), 0, clamp(z + stepZ * dz, min.z(), max.z()));
                    if (!columns.contains(column)) {
                        columns.add(column);
                    }
                }
            }
        }
        return columns;
    }

    /**
     * The highest place in a column where somebody can stand with the feet between {@code bottom} and {@code top}.
     *
     * @param region whether a position still belongs to the region - a polygon is smaller than the box around it
     */
    public static Optional<Point> in(Point column, int bottom, int top, Blocks blocks, Inside region) {
        for (int y = top; y >= bottom; y--) {
            if (region.contains(column.x(), y, column.z()) && blocks.carries(column.x(), y - 1, column.z())
                    && blocks.free(column.x(), y, column.z()) && blocks.free(column.x(), y + 1, column.z())) {
                return Optional.of(new Point(column.x(), y, column.z()));
            }
        }
        return Optional.empty();
    }

    @FunctionalInterface
    public interface Inside {
        boolean contains(int x, int y, int z);
    }

    private static int middle(int from, int to) {
        return (int) (((long) from + to) >> 1);
    }

    private static int clamp(int value, int from, int to) {
        return Math.max(from, Math.min(to, value));
    }
}
