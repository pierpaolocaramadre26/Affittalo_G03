package it.unicas.se.affittalo.model;

/**
 * Whether an item is visible to renters. Only ACTIVE items appear in the list
 * (user story #8, criterion 1); suspending an item (Sprint IV) hides it without
 * deleting it.
 */
public enum ItemStatus {
    ACTIVE,
    SUSPENDED
}
