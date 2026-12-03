package com.clarkcounty.ccupdates;

import com.clarkcounty.ccupdates.core.Access;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class Listeners implements Listener {
    private final CCUpdatesPlugin plugin;
    private final Map<UUID, Long> cooldown = new ConcurrentHashMap<>();

    Listeners(CCUpdatesPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInteract(PlayerInteractEntityEvent e) {
        if (e instanceof PlayerInteractAtEntityEvent) return;
        Entity t = e.getRightClicked();
        if (!plugin.npc().isUpdatesNpc(t)) return;
        e.setCancelled(true); // never open the villager trade UI
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        if (!p.hasPermission(Access.USE)) return;
        long now = System.currentTimeMillis();
        Long last = cooldown.put(p.getUniqueId(), now);
        if (last != null && now - last < 1000) return;
        plugin.book().open(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) { if (plugin.npc().isUpdatesNpc(e.getEntity())) e.setCancelled(true); }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        int delay = Math.max(1, plugin.getConfig().getInt("join-notification.delay-ticks", 80));
        Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.announcer().notifyOnJoin(p), delay);
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { cooldown.remove(e.getPlayer().getUniqueId()); }

    @EventHandler
    public void onChunk(ChunkLoadEvent e) {
        var placed = plugin.npc().placed();
        if (placed == null || !e.getWorld().getName().equals(placed.world())) return;
        if (e.getChunk().getX() == ((int) Math.floor(placed.x())) >> 4 && e.getChunk().getZ() == ((int) Math.floor(placed.z())) >> 4)
            Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.npc().refresh(), 5L);
    }
}
