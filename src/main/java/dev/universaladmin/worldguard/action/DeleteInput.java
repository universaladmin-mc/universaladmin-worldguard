package dev.universaladmin.worldguard.action;

import dev.universaladmin.worldguard.region.Region;
import dev.universaladmin.worldguard.region.RegionKey;
import java.util.List;

/**
 * @param shown    the region that staff were asked about
 * @param children the ids of the regions that inherited from it by then, sorted
 */
public record DeleteInput(Region shown, List<String> children) {

    public RegionKey region() {
        return shown.key();
    }
}
