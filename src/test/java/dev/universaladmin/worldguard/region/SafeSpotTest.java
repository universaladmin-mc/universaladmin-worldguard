package dev.universaladmin.worldguard.region;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.universaladmin.worldguard.region.Region.Point;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SafeSpotTest {

    /** Ground up to and including {@code top}, with some blocks taken out or put in. */
    private record Ground(int top, Set<Integer> holes, Set<Integer> extra) implements SafeSpot.Blocks {

        private boolean solid(int y) {
            return (y <= top || extra.contains(y)) && !holes.contains(y);
        }

        @Override
        public boolean carries(int x, int y, int z) {
            return solid(y);
        }

        @Override
        public boolean free(int x, int y, int z) {
            return !solid(y);
        }
    }

    private static final Point COLUMN = new Point(8, 0, 8);
    private static final SafeSpot.Inside EVERYWHERE = (x, y, z) -> true;

    @Test
    void looksInTheMiddleFirstAndNeverOutside() {
        List<Point> columns = SafeSpot.columns(new Point(-100, 0, 20), new Point(100, 255, 60));

        assertEquals(new Point(0, 0, 40), columns.getFirst());
        assertTrue(columns.size() <= 17, columns.toString());
        assertTrue(columns.stream().allMatch(column -> column.x() >= -100 && column.x() <= 100 && column.z() >= 20 && column.z() <= 60));
        assertEquals(columns.size(), Set.copyOf(columns).size());
    }

    @Test
    void aRegionOfOneColumnHasOneColumn() {
        assertEquals(List.of(new Point(5, 0, 5)), SafeSpot.columns(new Point(5, 0, 5), new Point(5, 9, 5)));
    }

    @Test
    void regionsAsBigAsAWorldDoNotOverflow() {
        List<Point> columns = SafeSpot.columns(new Point(-2_000_000_000, 0, -2_000_000_000), new Point(2_000_000_000, 0, 2_000_000_000));

        assertEquals(new Point(0, 0, 0), columns.getFirst());
        assertTrue(columns.contains(new Point(2_000_000_000, 0, 2_000_000_000)), columns.toString());
    }

    @Test
    void standsOnTheGround() {
        assertEquals(Optional.of(new Point(8, 65, 8)), SafeSpot.in(COLUMN, 0, 200, new Ground(64, Set.of(), Set.of()), EVERYWHERE));
    }

    @Test
    void aRoomNeedsTwoBlocksOfAir() {
        // One free block at 40 is too low, two at 50 and 51 are enough; the region ends below the surface.
        Ground ground = new Ground(64, Set.of(40, 50, 51), Set.of());

        assertEquals(Optional.of(new Point(8, 50, 8)), SafeSpot.in(COLUMN, 0, 60, ground, EVERYWHERE));
        assertEquals(Optional.empty(), SafeSpot.in(COLUMN, 0, 45, ground, EVERYWHERE));
    }

    @Test
    void nowhereToStandInTheAirOrOutsideOfAPolygon() {
        Ground ground = new Ground(64, Set.of(), Set.of());

        assertEquals(Optional.empty(), SafeSpot.in(COLUMN, 100, 200, ground, EVERYWHERE));
        assertEquals(Optional.empty(), SafeSpot.in(COLUMN, 0, 200, ground, (x, y, z) -> false));
    }
}
