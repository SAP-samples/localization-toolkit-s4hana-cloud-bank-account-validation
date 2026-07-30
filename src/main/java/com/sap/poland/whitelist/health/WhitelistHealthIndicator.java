package com.sap.poland.whitelist.health;

import com.sap.poland.whitelist.service.WhitelistService;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Reports whether the List of VAT payers held in this instance's memory is the one
 * for today. Surfaces at {@code /actuator/health} under the component {@code whitelist}.
 *
 * <p>This reflects per-instance data freshness (the list is loaded in memory by
 * {@code /download}). Keep the Cloud Foundry container health-check on the default
 * (port) so a not-yet-loaded list does not trigger restarts; use this endpoint for
 * monitoring/dashboards.
 */
@Component
public class WhitelistHealthIndicator implements HealthIndicator {

    private final WhitelistService service;

    WhitelistHealthIndicator(WhitelistService service) {
        this.service = service;
    }

    @Override
    public Health health() {
        boolean current = service.isCurrent();
        String loaded = service.loadedDate();
        Health.Builder builder = current ? Health.up() : Health.down();
        return builder
                .withDetail("expectedDate", service.currentKeyDate())
                .withDetail("loadedDate", loaded == null ? "none" : loaded)
                .withDetail("current", current)
                .build();
    }
}
