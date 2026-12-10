package it.unicas.se.affittalo.model;

/**
 * Whether an item is visible to renters. Only ACTIVE items appear in the list
 * (user story #8, criterion 1); suspending an item (Sprint IV) hides it without
 * deleting it.
 */
public enum ItemStatus {
    ACTIVE,
    SUSPENDED,

    /**
     * Deleted by its owner (Sprint III): the row stays, so the bookings that
     * point to it keep working, but the item is no longer shown, not even in
     * «I miei annunci» (user story #156, criterion 4).
     */
    DELETED
}
