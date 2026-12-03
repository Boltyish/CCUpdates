package com.clarkcounty.ccupdates.gui;

import com.clarkcounty.ccupdates.CCUpdatesPlugin;
import com.clarkcounty.ccupdates.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** One-shot chat prompts used by the admin GUI (type a value instead of using an anvil/sign). */
public final class PromptManager implements Listener {
    private final CCUpdatesPlugin plugin;
    private final Map<UUID, Consumer<String>> pending = new ConcurrentHashMap<>();

    public PromptManager(CCUpdatesPlugin plugin) { this.plugin = plugin; }

    public void ask(Player p, String question, Consumer<String> answer) {
        pending.put(p.getUniqueId(), answer);
        p.closeInventory();
        p.sendMessage(Text.color("&6&lEdit &8» &7" + question + " &8(type &fcancel&8 to abort)"));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onChat(AsyncPlayerChatEvent e) {
        Consumer<String> c = pending.remove(e.getPlayer().getUniqueId());
        if (c == null) return;
        e.setCancelled(true);
        String msg = e.getMessage();
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (msg.equalsIgnoreCase("cancel")) { p.sendMessage(Text.color("&7Cancelled.")); return; }
            if (!plugin.isOwner(p)) { p.sendMessage(Text.color(plugin.getConfig().getString("messages.no-permission", "&cNo permission."))); return; }
            c.accept(msg);
        });
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { pending.remove(e.getPlayer().getUniqueId()); }
}
