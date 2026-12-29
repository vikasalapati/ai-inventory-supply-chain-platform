package com.platform.inventory.common.cache;

/**
 * Lightweight domain event published after inventory/catalog/PO/alert changes.
 * Listeners run AFTER_COMMIT so Redis is never invalidated for a rolled-back transaction!
 */
public record DashboardChangedEvent(String reason) {
}
