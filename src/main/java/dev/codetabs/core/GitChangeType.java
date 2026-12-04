package dev.codetabs.core;

/** Independent of IDE-specific range constants. The order defines collision lanes. */
public enum GitChangeType {
    ADDED(1, "Added"), MODIFIED(2, "Modified"), DELETED(4, "Deleted");

    public final int mask;
    public final String label;

    GitChangeType(int mask, String label) {
        this.mask = mask;
        this.label = label;
    }
}
