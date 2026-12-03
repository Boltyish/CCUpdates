package com.clarkcounty.ccupdates.api;

import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.Optional;

/**
 * Safe accessor. Returns empty when CCUpdates is missing, disabled or implements an incompatible
 * major API version - never throws.
 */
public final class UpdatesApi {
    private UpdatesApi() { }

    public static Optional<UpdatesService> get() {
        try {
            RegisteredServiceProvider<UpdatesService> p =
                    Bukkit.getServicesManager().getRegistration(UpdatesService.class);
            if (p == null) return Optional.empty();
            UpdatesService s = p.getProvider();
            return s.getApiVersion() == UpdatesService.API_VERSION ? Optional.of(s) : Optional.empty();
        } catch (LinkageError | RuntimeException e) {
            return Optional.empty();
        }
    }
}
