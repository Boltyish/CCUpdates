package com.clarkcounty.ccupdates;

import com.clarkcounty.ccupdates.api.*;
import com.clarkcounty.ccupdates.core.UpdateEntry;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Optional;

/** Bukkit service implementation; every mutation is persisted, reflected in the book and announced. */
public final class UpdatesServiceImpl implements UpdatesService {
    private final CCUpdatesPlugin plugin;

    public UpdatesServiceImpl(CCUpdatesPlugin plugin) { this.plugin = plugin; }

    @Override public int getApiVersion() { return API_VERSION; }

    @Override public RegisterResult register(Plugin caller, UpdateSpec spec) {
        if (caller == null || spec == null) return RegisterResult.REJECTED_INVALID;
        RegisterResult r = plugin.store().register(caller.getName(), spec);
        if (r == RegisterResult.CREATED || r == RegisterResult.UPDATED) plugin.changed();
        return r;
    }

    @Override public ReleaseResult release(Plugin caller, String id) {
        if (caller == null || id == null) return ReleaseResult.NOT_FOUND;
        Optional<UpdateEntry> e = plugin.store().get(id);
        boolean proven = e.isPresent() && isLive(caller, e.get().version);
        ReleaseResult r = plugin.store().release(id, caller.getName(), proven,
                "plugin " + caller.getName() + " " + caller.getDescription().getVersion() + " enabled on live server");
        if (r == ReleaseResult.RELEASED) plugin.changed();
        return r;
    }

    /** Live deployment proof: plugin registered with Bukkit, enabled, and at the entry's version (if it has one). */
    static boolean isLive(Plugin p, String entryVersion) {
        Plugin installed = Bukkit.getPluginManager().getPlugin(p.getName());
        if (installed != p || !p.isEnabled()) return false;
        return versionMatches(entryVersion, p.getDescription().getVersion());
    }

    public static boolean versionMatches(String entryVersion, String pluginVersion) {
        if (entryVersion == null || entryVersion.isBlank()) return true;
        String a = entryVersion.trim().toLowerCase().replaceFirst("^v", ""), b = pluginVersion.trim().toLowerCase().replaceFirst("^v", "");
        return a.equals(b);
    }

    @Override public Optional<UpdateView> find(String id) { return plugin.store().get(id).map(UpdateEntry::view); }
    @Override public List<UpdateView> list() { return plugin.store().views(); }
}
