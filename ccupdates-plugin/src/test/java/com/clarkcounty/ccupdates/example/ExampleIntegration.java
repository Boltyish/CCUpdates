package com.clarkcounty.ccupdates.example;

import com.clarkcounty.ccupdates.api.*;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.LocalDate;
import java.util.List;

/**
 * Reusable integration pattern for any CCSMP plugin (CCRewards, CCCrates, ...).
 * Copy the two classes into your plugin, add {@code softdepend: [CCUpdates]} to plugin.yml and compile
 * against ccupdates-api (scope provided). It is compiled by CCUpdates' own build so it cannot rot.
 *
 * <p>Safe when CCUpdates is missing: the API classes are only touched inside {@link Hook}, which is
 * never loaded unless CCUpdates is enabled, and every call is wrapped.
 */
public final class ExampleIntegration extends JavaPlugin {

    @Override public void onEnable() {
        // ... your normal startup ...
        if (Bukkit.getPluginManager().isPluginEnabled("CCUpdates")) {
            try {
                Hook.register(this);
                // Release only once the plugin is genuinely up: run next tick, after enable has completed.
                Bukkit.getScheduler().runTask(this, () -> {
                    try { Hook.releaseIfHealthy(this, true /* your own smoke test result */); }
                    catch (LinkageError | RuntimeException e) { getLogger().warning("CCUpdates release skipped: " + e); }
                });
            } catch (LinkageError | RuntimeException e) {
                getLogger().warning("CCUpdates integration disabled: " + e); // never fail startup over a changelog
            }
        }
    }

    /** Only this class references CCUpdates types, so a missing CCUpdates cannot break class loading of the plugin. */
    static final class Hook {
        static final String ENTRY_ID = "ccexample-1-0-0"; // stable forever: lowercase [a-z0-9_-], max 48

        static void register(Plugin plugin) {
            UpdatesApi.get().ifPresent(api -> {
                RegisterResult r = api.register(plugin, new UpdateSpec(
                        ENTRY_ID,
                        "CCExample v" + plugin.getDescription().getVersion(),
                        plugin.getDescription().getVersion(),
                        LocalDate.of(2026, 12, 4), null,
                        UpdateStatus.IN_DEVELOPMENT,          // never RELEASED here; see release()
                        List.of("Short, player-facing description.", "Second line.")));
                plugin.getLogger().info("Changelog entry " + ENTRY_ID + ": " + r); // CREATED / UNCHANGED / ...
            });
        }

        static void releaseIfHealthy(Plugin plugin, boolean smokeTestPassed) {
            if (!smokeTestPassed) return;
            UpdatesApi.get().ifPresent(api -> {
                ReleaseResult r = api.release(plugin, ENTRY_ID);  // CCUpdates re-checks enabled + version
                plugin.getLogger().info("Changelog release " + ENTRY_ID + ": " + r);
            });
        }
    }
}
