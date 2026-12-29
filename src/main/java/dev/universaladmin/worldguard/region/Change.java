package dev.universaladmin.worldguard.region;

/**
 * What a change did, for the audit log; {@code null} is "not set".
 */
public record Change(String before, String after) {
}
