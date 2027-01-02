package com.pisan.core;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/**
 * Savasta olen oyuncu hemen donemez: kingdoms.war-spectate-minutes kadar izleyici modunda savas alanini izler.
 * Sure oyuncunun uzerinde saklanir (cikip girince devam eder); sure dolunca ya da savas bitince evinde/krallik merkezinde dogar.
 */
public final class WarWatch implements Listener {
    private final PisanCore plugin;
    /** Bitis zamani (ms). 0: oldu ama daha dogmadi, sure dogunca baslar. */
    private final NamespacedKey key;
    private final Map<UUID, Location> good = new HashMap<>();
    private final Map<UUID, Long> leaving = new HashMap<>();

    /** Izlerken calisan komutlar; gerisi (isinlanma, market, menu...) kapali. */
    private static final Set<String> FREE = Set.of("msg", "tell", "w", "r", "reply", "me", "help", "bal", "para", "baltop", "siralama", "scoreboard", "sb", "3d",
            "ban", "kick", "pisancore", "pisanbot", "op", "deop", "stop", "gamemode");
    private static final Set<String> KINGDOM = Set.of("bilgi", "liste", "sira", "s", "sohbet", "yatir", "teslim", "baris");

    public WarWatch(PisanCore plugin) { this.plugin = plugin; key = new NamespacedKey(plugin, "war_watch"); }
    public void start() { Bukkit.getScheduler().runTaskTimer(plugin, () -> { for (Player p : List.copyOf(Bukkit.getOnlinePlayers())) tick(p); }, 20L, 10L); }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private long length() { return (long) (plugin.getConfig().getDouble("kingdoms.war-spectate-minutes", 5) * 60_000); }
    private Long end(Player p) { return p.getPersistentDataContainer().get(key, PersistentDataType.LONG); }
    private void end(Player p, long v) { p.getPersistentDataContainer().set(key, PersistentDataType.LONG, v); }
    /** Cezasi suruyor mu (suresi dolmamis ve savas bitmemis). */
    private boolean due(Player p) { Long t = end(p); return t != null && (t == 0 || t > System.currentTimeMillis()) && plugin.kingdoms().activeWar(p.getUniqueId()) != null; }
    public boolean watching(Player p) { return end(p) != null && plugin.smp().isSmp(p.getWorld()); }

    private void clear(Player p) { p.getPersistentDataContainer().remove(key); good.remove(p.getUniqueId()); leaving.remove(p.getUniqueId()); }

    // ======================= olum / dogma =======================
    /** Dusmanin eliyle ya da savasan kralliklarin topraginda olen izleyici olur. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity(), a = p.getKiller();
        if (length() <= 0 || !plugin.smp().isSmp(p.getWorld())) return;
        var w = plugin.kingdoms().activeWar(p.getUniqueId());
        if (w == null) return;
        boolean enemy = a != null && plugin.kingdoms().atWar(plugin.kingdoms().of(p.getUniqueId()), plugin.kingdoms().of(a.getUniqueId()));
        if (enemy || plugin.kingdoms().field(w, p.getLocation())) end(p, 0);
    }

    /** Izleyici olacaksa dogacagi yer (oldugu yerin biraz ustu), yoksa null. SmpManager.onRespawn sorar. */
    Location spot(Player p) {
        if (end(p) == null) return null;
        if (!due(p)) { clear(p); return null; } // olum ekranindayken savas bitti
        end(p, System.currentTimeMillis() + length());
        Location l = deathSpot(p);
        if (l == null) l = plugin.kingdoms().spawnSpot(p.getUniqueId());
        if (l == null) { clear(p); return null; }
        l = l.clone().add(0, 2, 0); l.setPitch(30); good.put(p.getUniqueId(), l);
        return l;
    }
    private Location deathSpot(Player p) {
        Location l = p.getLastDeathLocation();
        if (l == null || !l.getWorld().equals(plugin.smp().world())) return null;
        l = l.clone(); l.setY(Math.max(l.getWorld().getMinHeight() + 4, l.getY())); return l;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        if (end(p) == null) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || end(p) == null) return;
            tick(p);
            p.sendTitle("§c§lÖLDÜN", "§7" + Math.round(length() / 60_000.0) + " dakika savaşı izleyeceksin", 5, 60, 15);
            p.sendMessage(pre() + "§7Savaşta öldün, §e" + Util.time(length() / 1000) + " §7boyunca savaşı izleyeceksin. Birine §esol tıklarsan §7onun gözünden izlersin, §eeğilince §7çıkarsın.");
        });
    }

    /** /smp ile girerken: null = her zamanki gibi son konumu. Cezasi lobide bittiyse havada kalmasin diye guvenli yeri. */
    Location entry(Player p) {
        if (end(p) == null || due(p)) return null;
        clear(p); return plugin.smp().home(p);
    }

    // ======================= izleme =======================
    private void tick(Player p) {
        Long t = end(p);
        if (t == null || p.isDead()) return;
        if (!plugin.smp().isSmp(p.getWorld())) { if (p.getGameMode() == GameMode.SPECTATOR) p.setGameMode(GameMode.SURVIVAL); return; } // lobide izleyici kalmaz
        long now = System.currentTimeMillis(); UUID id = p.getUniqueId();
        if (t == 0) end(p, t = now + length());
        if (p.getGameMode() != GameMode.SPECTATOR) p.setGameMode(GameMode.SPECTATOR);
        if (!due(p) || t - now < 2000) { release(p, now); return; }
        leaving.remove(id);
        Location l = p.getLocation();
        if (allowed(p, l)) good.put(id, l);
        else {
            Location back = good.get(id); if (back == null) back = deathSpot(p); if (back == null) back = plugin.kingdoms().spawnSpot(id);
            if (back != null) { p.setSpectatorTarget(null); p.teleport(back); p.sendMessage(pre() + "§cSadece savaş alanını izleyebilirsin."); }
        }
        p.sendActionBar("§c☠ Savaşı izliyorsun §8| §7dönmene: §e" + Util.time((t - now) / 1000));
    }

    /** Izleyebilecegi yer: savasan iki kralligin topragi ve oldugu yerin cevresi. */
    private boolean allowed(Player p, Location l) {
        var w = plugin.kingdoms().activeWar(p.getUniqueId());
        if (w != null && plugin.kingdoms().field(w, l)) return true;
        Location d = deathSpot(p);
        return d != null && d.getWorld().equals(l.getWorld()) && Math.hypot(d.getX() - l.getX(), d.getZ() - l.getZ()) < 64;
    }

    /** Once dogacagi yerin arazisi arkada yuklenir, iki saniye sonra oyuna doner. */
    private void release(Player p, long now) {
        Long at = leaving.get(p.getUniqueId());
        if (at == null) { leaving.put(p.getUniqueId(), now + 2000); plugin.kingdoms().preload(p.getUniqueId()); return; }
        if (now < at) return;
        p.setSpectatorTarget(null); p.setFallDistance(0);
        if (!p.teleport(plugin.smp().home(p))) return;
        clear(p); p.setGameMode(GameMode.SURVIVAL);
        p.sendTitle("§a§lGERİ DÖNDÜN", "§7" + (plugin.kingdoms().activeWar(p.getUniqueId()) != null ? "Savaş sürüyor!" : "Savaş bitti"), 5, 40, 10);
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { good.remove(e.getPlayer().getUniqueId()); leaving.remove(e.getPlayer().getUniqueId()); }
    @EventHandler(priority = EventPriority.MONITOR) public void onWorld(PlayerChangedWorldEvent e) { tick(e.getPlayer()); }

    // ======================= kisitlar =======================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpectate(PlayerTeleportEvent e) { // izleyici menusunden uzaktaki bir oyuncuya atlamak
        if (e.getCause() != PlayerTeleportEvent.TeleportCause.SPECTATE || !watching(e.getPlayer()) || allowed(e.getPlayer(), e.getTo())) return;
        e.setCancelled(true); e.getPlayer().sendMessage(pre() + "§cO oyuncu savaş alanında değil.");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!watching(e.getPlayer())) return;
        String[] a = e.getMessage().substring(1).trim().toLowerCase(Locale.ROOT).split("\\s+"); String c = a[0].substring(a[0].indexOf(':') + 1);
        if (FREE.contains(c) || Set.of("krallik", "kr", "krallık", "kingdom").contains(c) && a.length > 1 && KINGDOM.contains(a[1])) return;
        e.setCancelled(true); e.getPlayer().sendMessage(pre() + "§cSavaşı izlerken bu komutu kullanamazsın.");
    }

    @EventHandler(priority = EventPriority.LOWEST) public void onUse(PlayerInteractEvent e) { if (watching(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void onUse(PlayerInteractEntityEvent e) { if (watching(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void onOpen(InventoryOpenEvent e) { if (e.getPlayer() instanceof Player p && watching(p)) e.setCancelled(true); }
}
