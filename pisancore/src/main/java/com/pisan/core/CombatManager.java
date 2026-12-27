package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.*;

/**
 * Savas kilidi: oyuncuya vuran ve vurulan 15 sn boyunca isinlanma komutlarini kullanamaz.
 * Kilitliyken oyundan cikan olur (esyalari duser).
 */
public final class CombatManager implements Listener {

    private final PisanCore plugin;
    private final Map<UUID, Long> tagged = new HashMap<>();

    public CombatManager(PisanCore plugin) { this.plugin = plugin; }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private long seconds() { return plugin.getConfig().getLong("combat.seconds", 15); }

    public void start() { Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L); }

    public boolean inCombat(Player p) {
        Long t = tagged.get(p.getUniqueId());
        return t != null && t > System.currentTimeMillis();
    }

    public long left(Player p) {
        Long t = tagged.get(p.getUniqueId());
        return t == null ? 0 : Math.max(0, (t - System.currentTimeMillis() + 999) / 1000);
    }

    private void tag(Player p) {
        boolean was = inCombat(p);
        tagged.put(p.getUniqueId(), System.currentTimeMillis() + seconds() * 1000);
        if (!was) p.sendMessage(pre() + "§cSavaştasın! §7" + seconds() + " sn boyunca ışınlanamazsın, çıkarsan ölürsün.");
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Long>> i = tagged.entrySet().iterator(); i.hasNext(); ) {
            var e = i.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) { i.remove(); continue; }
            if (e.getValue() <= now) {
                i.remove();
                p.sendActionBar(PisanCore.color("&aArtık savaşta değilsin."));
            } else p.sendActionBar(PisanCore.color("&c⚔ Savaş: &f" + left(p) + " sn"));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        Player a = e.getDamager() instanceof Player x ? x
                : e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player x ? x : null;
        if (a == null || a.equals(v)) return;
        if (v.getWorld().getName().equals(DuelManager.WORLD)) return; // duel kendi kurallarini uygular
        tag(a); tag(v);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) { tagged.remove(e.getEntity().getUniqueId()); }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (!inCombat(p)) return;
        tagged.remove(p.getUniqueId());
        p.setHealth(0);
        plugin.broadcast(plugin.store().mode(p.getUniqueId()), pre() + "§c" + p.getName() + " savaştan kaçtı ve öldü!");
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (!inCombat(p) || p.hasPermission("pisancore.admin")) return;
        String c = e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        int colon = c.indexOf(':');
        if (colon >= 0) c = c.substring(colon + 1);
        if (plugin.getConfig().getStringList("combat.blocked-commands").contains(c)) {
            e.setCancelled(true);
            p.sendMessage(pre() + "§cSavaştayken bu komutu kullanamazsın. §7(" + left(p) + " sn)");
        }
    }
}
