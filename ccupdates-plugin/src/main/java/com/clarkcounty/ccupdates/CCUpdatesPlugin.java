package com.clarkcounty.ccupdates;

import com.clarkcounty.ccupdates.api.UpdatesService;
import com.clarkcounty.ccupdates.book.BookService;
import com.clarkcounty.ccupdates.cmd.UpdatesCommand;
import com.clarkcounty.ccupdates.core.Access;
import com.clarkcounty.ccupdates.core.LoadResult;
import com.clarkcounty.ccupdates.core.UpdateStore;
import com.clarkcounty.ccupdates.gui.AdminGui;
import com.clarkcounty.ccupdates.gui.PromptManager;
import com.clarkcounty.ccupdates.npc.NpcManager;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.time.Clock;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class CCUpdatesPlugin extends JavaPlugin {
    private UpdateStore store;
    private BookService book;
    private SeenStore seen;
    private NpcManager npc;
    private Announcer announcer;
    private AdminGui gui;
    private boolean loadedOnce;

    @Override
    public void onEnable() {
        long start = System.currentTimeMillis();
        saveDefaultConfig();
        File ymlFile = new File(getDataFolder(), "updates.yml");
        if (!ymlFile.exists()) saveResource("updates.yml", false);
        store = new UpdateStore(ymlFile.toPath(), Clock.systemUTC());
        LoadResult r = store.load();
        loadedOnce = r.ok();
        if (!r.ok()) getLogger().severe("updates.yml could not be loaded (" + r.summary() + "). The file is left untouched; fix it and run /updates reload.");
        r.warnings().forEach(w -> getLogger().warning("updates.yml: " + w));
        seen = new SeenStore(new File(getDataFolder(), "seen.yml"), start);
        book = new BookService(this);
        announcer = new Announcer(this, start);
        npc = new NpcManager(this);
        PromptManager prompts = new PromptManager(this);
        gui = new AdminGui(this, prompts);

        getServer().getServicesManager().register(UpdatesService.class, new UpdatesServiceImpl(this), this, ServicePriority.Normal);
        getServer().getPluginManager().registerEvents(new Listeners(this), this);
        getServer().getPluginManager().registerEvents(prompts, this);
        getServer().getPluginManager().registerEvents(gui, this);
        UpdatesCommand cmd = new UpdatesCommand(this);
        for (String n : new String[]{"updates", "changelog"}) {
            PluginCommand pc = getCommand(n);
            if (pc != null) { pc.setExecutor(cmd); pc.setTabCompleter(cmd); }
        }
        if (r.ok() && !r.newlyPublished().isEmpty()) changed();
        // maintenance: NPC/hologram refresh, seen flush, optional auto-reload
        Bukkit.getScheduler().runTaskTimer(this, () -> { npc.refresh(); seen.flush(); }, 100L, 600L);
        scheduleAutoReload();
        Bukkit.getScheduler().runTaskLater(this, () -> npc.refresh(), 60L);
        getLogger().info("CCUpdates " + getDescription().getVersion() + " enabled: " + store.sorted(true).size() + " entries, API v" + UpdatesService.API_VERSION);
    }

    @Override
    public void onDisable() {
        Bukkit.getScheduler().cancelTasks(this);
        getServer().getServicesManager().unregisterAll(this);
        if (npc != null) npc.shutdown();
        if (seen != null) seen.flush();
    }

    private void scheduleAutoReload() {
        if (!getConfig().getBoolean("auto-reload.enabled", true)) return;
        long period = Math.max(2, getConfig().getInt("auto-reload.interval-seconds", 5)) * 20L;
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (store.changedOnDisk()) { String res = reloadAll(); getLogger().info("Detected file change; " + res); }
            else if (cfgChanged()) { String res = reloadAll(); getLogger().info("Detected config change; " + res); }
        }, period, period);
    }

    private long cfgStamp = -1;
    private boolean cfgChanged() {
        File f = new File(getDataFolder(), "config.yml");
        long m = f.lastModified();
        if (cfgStamp < 0) { cfgStamp = m; return false; }
        if (m != cfgStamp) { cfgStamp = m; return true; }
        return false;
    }

    /** Reloads config.yml and updates.yml without a restart. Never discards good data on a bad file. */
    public String reloadAll() {
        reloadConfig();
        cfgStamp = new File(getDataFolder(), "config.yml").lastModified();
        LoadResult r = store.load();
        if (r.ok()) loadedOnce = true;
        r.warnings().forEach(w -> getLogger().warning("updates.yml: " + w));
        r.errors().forEach(w -> getLogger().severe("updates.yml: " + w));
        changed();
        return r.summary();
    }

    /** Call after any store mutation: persist, refresh book/hologram, announce new releases. */
    public void changed() {
        if (loadedOnce) {
            try { store.save(); } catch (IOException e) { getLogger().severe("Could not save updates.yml: " + e.getMessage()); }
        }
        book.invalidate();
        announcer.checkNew();
        if (npc != null) npc.refresh();
    }

    // ------------------------------------------------------------- permission helpers
    private Set<UUID> ownerUuids() {
        Set<UUID> s = new HashSet<>();
        for (String x : getConfig().getStringList("owner.uuids")) {
            try { s.add(UUID.fromString(x.trim())); } catch (IllegalArgumentException ignored) { getLogger().warning("owner.uuids: bad UUID '" + x + "'"); }
        }
        return s;
    }

    public boolean isOwner(CommandSender s) {
        return Access.isOwner(s instanceof ConsoleCommandSender, s::hasPermission, s instanceof Player p ? p.getUniqueId() : null, ownerUuids());
    }

    public boolean canReload(CommandSender s) {
        return Access.canReload(s instanceof ConsoleCommandSender, s::hasPermission, s instanceof Player p ? p.getUniqueId() : null, ownerUuids());
    }

    public UpdateStore store() { return store; }
    public BookService book() { return book; }
    public SeenStore seen() { return seen; }
    public NpcManager npc() { return npc; }
    public Announcer announcer() { return announcer; }
    public AdminGui gui() { return gui; }
}
