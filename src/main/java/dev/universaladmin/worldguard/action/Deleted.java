package dev.universaladmin.worldguard.action;

import dev.universaladmin.worldguard.region.Region;
import java.util.List;

/**
 * What is gone.
 *
 * @param region   as it was
 * @param children the ids of the regions that inherited from it
 */
public record Deleted(Region region, List<String> children) {
}
