package dev.universaladmin.worldguard.region;

/** A position in a world. */
public record Place(String world, double x, double y, double z) {

    public String block() {
        return (long) Math.floor(x) + ", " + (long) Math.floor(y) + ", " + (long) Math.floor(z);
    }
}
