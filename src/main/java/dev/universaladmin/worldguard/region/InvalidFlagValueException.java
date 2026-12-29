package dev.universaladmin.worldguard.region;

/** WorldGuard does not take this value for this flag. */
public final class InvalidFlagValueException extends Exception {

    private static final long serialVersionUID = 1L;

    private final boolean elsewhere;

    /** @param message WorldGuard's own explanation, in English */
    public InvalidFlagValueException(String message) {
        this(message, false);
    }

    private InvalidFlagValueException(String message, boolean elsewhere) {
        super(message == null ? "" : message);
        this.elsewhere = elsewhere;
    }

    /**
     * A place can only be set by a player in the same world: WorldGuard takes the world from whoever sets it, not from
     * the region.
     */
    public static InvalidFlagValueException notInThatWorld() {
        return new InvalidFlagValueException("Not in the world of the region.", true);
    }

    public boolean elsewhere() {
        return elsewhere;
    }
}
