package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Skyblock ve SMP'yi iki ayri sunucu gibi hissettirir: oyuncu listesi (TAB), sohbet ve olum mesajlari
 * sadece ayni moddaki oyunculara gider. Mod secimi, duel ve boss arenasi tarafsizdir (herkes gorunur).
 * Sohbette mesajin basina "!" koymak iki moda birden yazar.
 */
public final class ModeSeparator implements Listener {

    private static final String ALL = "all";
    private final PisanCore plugin;
    private final Map<UUID, String> groups = new ConcurrentHashMap<>(); // sohbet async oldugu icin onbellek

    public ModeSeparator(PisanCore plugin) { this.plugin = plugin; }

    public void start() { Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 20L, 20L); }

    private void refresh() {
        groups.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
        for (Player p : Bukkit.getOnlinePlayers()) {
            String m = plugin.invs().modeAt(p.getLocation());
            groups.put(p.getUniqueId(), m == null ? ALL : m);
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            int n = 0;
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (o.equals(p)) { n++; continue; }
                if (same(p.getUniqueId(), o.getUniqueId())) { n++; p.showPlayer(plugin, o); }
                else p.hidePlayer(plugin, o);
            }
            String g = groups.get(p.getUniqueId());
            String title = g.equals(InventoryManager.SMP) ? "&2&l⚔ PISAN SMP ⚔\n&7Krallıklar ve savaşlar dünyası"
                    : g.equals(InventoryManager.SKY) ? "&b&l☁ PISAN SKYBLOCK ☁\n&7Adanı büyüt, puanını yükselt" : "&6&l✦ PISAN SKYBLOCK/SMP ✦\n&7Bir mod seç: &f/menu";
            p.setPlayerListHeaderFooter(PisanCore.color("\n" + title + "\n"),
                    PisanCore.color("\n&7Burada: &f" + n + " &8| &7Tüm sunucu: &f" + Bukkit.getOnlinePlayers().size() + "\n&8İki moda birden yazmak için mesajın başına &f! &8koy\n"));
        }
    }

    private boolean same(UUID a, UUID b) {
        String x = groups.getOrDefault(a, ALL), y = groups.getOrDefault(b, ALL);
        return x.equals(ALL) || y.equals(ALL) || x.equals(y);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) { Bukkit.getScheduler().runTask(plugin, this::refresh); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        if (e.getMessage().length() > 1 && e.getMessage().startsWith("!")) {
            e.setMessage(e.getMessage().substring(1).trim());
            e.setFormat(PisanCore.color("&6[Genel] ") + e.getFormat());
            return;
        }
        UUID id = e.getPlayer().getUniqueId();
        e.getRecipients().removeIf(r -> !same(id, r.getUniqueId()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        var msg = e.deathMessage();
        if (msg == null) return;
        e.deathMessage(null);
        UUID id = e.getEntity().getUniqueId();
        for (Player p : Bukkit.getOnlinePlayers()) if (same(id, p.getUniqueId())) p.sendMessage(msg);
        Bukkit.getConsoleSender().sendMessage(msg);
    }
}
