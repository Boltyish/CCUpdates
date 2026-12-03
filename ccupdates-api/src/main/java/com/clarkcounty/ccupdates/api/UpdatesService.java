package com.clarkcounty.ccupdates.api;

import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Optional;

/**
 * Versioned Bukkit service published by CCUpdates. Obtain it with {@link UpdatesApi#get()}.
 * All methods are thread-safe and idempotent.
 */
public interface UpdatesService {

    /** Major API version; bumped only for breaking changes. */
    int API_VERSION = 1;

    /** API version implemented by the running CCUpdates. */
    int getApiVersion();

    /**
     * Idempotent upsert by {@link UpdateSpec#id()}. Never publishes: a requested RELEASED status is
     * stored as IN_DEVELOPMENT until {@link #release} succeeds. The calling plugin becomes the
     * entry's source; other plugins cannot overwrite it.
     */
    RegisterResult register(Plugin plugin, UpdateSpec spec);

    /**
     * Marks the entry RELEASED, announcing it. Succeeds only if {@code plugin} owns the entry, is enabled
     * on this live server and, when the entry has a version, runs exactly that version. Otherwise the
     * entry stays unreleased and {@link ReleaseResult#NOT_VERIFIED} is returned.
     */
    ReleaseResult release(Plugin plugin, String id);

    Optional<UpdateView> find(String id);

    /** Visible and hidden entries, newest first. */
    List<UpdateView> list();
}
