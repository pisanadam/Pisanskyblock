package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ComplexEntityPart;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.io.File;
import java.io.IOException;
import java.time.DayOfWeek;
import java.time.ZonedDateTime;
import java.util.*;

/**
 * SMP eklentileri:
 *  - Istatistik + siralama: oyuncu oldurme, kazilan blok, en uzun hayatta kalma (SMP'de gecen sure).
 *  - Haftalik End sifirlama (varsayilan Pazar 20:00) ve ejderha odulleri.
 */
public final class SmpExtras implements Listener {

    private static final class Stats { long kills, deaths, mined, life, best; }

    private final PisanCore plugin;
    private final File file;
    private final Map<UUID, Stats> stats = new HashMap<>();
    private final Map<UUID, Double> dragonDmg = new HashMap<>();
    private long lastEndReset;
    private boolean dirty;

    public SmpExtras(PisanCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "smp-stats.yml");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private boolean smp(org.bukkit.World w) { return plugin.smp() != null && plugin.smp().isSmp(w); }
    private Stats st(UUID id) { return stats.computeIfAbsent(id, k -> new Stats()); }

    public void start() {
        if (file.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            lastEndReset = y.getLong("last-end-reset", System.currentTimeMillis());
            var ps = y.getConfigurationSection("players");
            if (ps != null) for (String u : ps.getKeys(false)) {
                Stats s = new Stats();
                s.kills = ps.getLong(u + ".kills"); s.deaths = ps.getLong(u + ".deaths"); s.mined = ps.getLong(u + ".mined");
                s.life = ps.getLong(u + ".life"); s.best = ps.getLong(u + ".best");
                stats.put(UUID.fromString(u), s);
            }
        } else lastEndReset = System.currentTimeMillis();
        // her dakika: SMP'deki oyunculara hayatta kalma suresi ekle, End sifirlama kontrolu
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) if (smp(p.getWorld()) && !p.isDead() && p.getGameMode() == GameMode.SURVIVAL) {
                Stats s = st(p.getUniqueId());
                s.life += 60;
                if (s.life > s.best) s.best = s.life;
                dirty = true;
            }
            checkEndReset();
            save();
        }, 1200L, 1200L);
    }

    public void save() {
        if (!dirty) return;
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        y.set("last-end-reset", lastEndReset);
        for (var e : stats.entrySet()) {
            String k = "players." + e.getKey();
            Stats s = e.getValue();
            y.set(k + ".kills", s.kills); y.set(k + ".deaths", s.deaths); y.set(k + ".mined", s.mined);
            y.set(k + ".life", s.life); y.set(k + ".best", s.best);
        }
        try { plugin.getDataFolder().mkdirs(); Util.save(y, file); } catch (IOException ex) { plugin.getLogger().severe("smp-stats.yml: " + ex.getMessage()); }
    }

    public long kills(UUID id) { Stats s = stats.get(id); return s == null ? 0 : s.kills; }
    public long life(UUID id) { Stats s = stats.get(id); return s == null ? 0 : s.life; }

    // ======================= istatistik olaylari =======================
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        if (!smp(v.getWorld())) return;
        Stats s = st(v.getUniqueId());
        s.deaths++; s.life = 0; dirty = true;
        Player k = v.getKiller();
        if (k != null && !k.equals(v)) {
            st(k.getUniqueId()).kills++;
            if (plugin.clans() != null) plugin.clans().addPoints(InventoryManager.SMP, k.getUniqueId(), plugin.getConfig().getLong("clans.points.kill", 5));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (e.getPlayer().getGameMode() != GameMode.SURVIVAL || !smp(e.getBlock().getWorld())) return;
        st(e.getPlayer().getUniqueId()).mined++;
        dirty = true;
    }

    // ======================= siralama =======================
    public void printTop(CommandSender s) {
        top(s, "&c&l⚔ SMP Öldürme", x -> x.kills, v -> v + " öldürme");
        top(s, "&6&l⛏ SMP Kazılan Blok", x -> x.mined, v -> PisanCore.fmt(v) + " blok");
        top(s, "&a&l❤ En Uzun Hayatta Kalma", x -> x.best, v -> Util.time(v));
    }

    private void top(CommandSender s, String title, java.util.function.ToLongFunction<Stats> f, java.util.function.LongFunction<String> fmt) {
        s.sendMessage(PisanCore.color(title));
        List<Map.Entry<UUID, Stats>> l = new ArrayList<>(stats.entrySet());
        l.removeIf(e -> f.applyAsLong(e.getValue()) <= 0);
        l.sort((a, b) -> Long.compare(f.applyAsLong(b.getValue()), f.applyAsLong(a.getValue())));
        if (l.isEmpty()) s.sendMessage(PisanCore.color(" &7Henüz veri yok."));
        for (int i = 0; i < Math.min(5, l.size()); i++)
            s.sendMessage(PisanCore.color(" &e" + (i + 1) + ". &f" + plugin.store().name(l.get(i).getKey()) + " &8- &7" + fmt.apply(f.applyAsLong(l.get(i).getValue()))));
    }

    // ======================= End sifirlama =======================
    private void checkEndReset() {
        DayOfWeek day;
        try { day = DayOfWeek.valueOf(plugin.getConfig().getString("smp.end-reset.day", "SUNDAY").toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { day = DayOfWeek.SUNDAY; }
        if (!plugin.getConfig().getBoolean("smp.end-reset.enabled", true)) return;
        int hour = plugin.getConfig().getInt("smp.end-reset.hour", 20);
        ZonedDateTime now = ZonedDateTime.now(Util.TZ);
        ZonedDateTime slot = now.with(java.time.temporal.TemporalAdjusters.previousOrSame(day)).withHour(hour).withMinute(0).withSecond(0).withNano(0);
        if (slot.isAfter(now)) slot = slot.minusWeeks(1);
        long slotMs = slot.toInstant().toEpochMilli();
        long untilNext = slot.plusWeeks(1).toInstant().toEpochMilli() - System.currentTimeMillis();
        if (untilNext <= 10 * 60_000L && untilNext > 9 * 60_000L)
            plugin.broadcast(InventoryManager.SMP, pre() + "§d10 dakika sonra SMP End dünyası sıfırlanacak! §7Oradaysan eşyalarını topla.");
        if (lastEndReset < slotMs) resetEnd();
    }

    public void resetEnd() {
        lastEndReset = System.currentTimeMillis();
        dirty = true;
        if (plugin.smp().resetEnd()) {
            plugin.broadcast(InventoryManager.SMP, pre() + "§d§lSMP End dünyası sıfırlandı! §eEjderha geri döndü, kesen ekip ödül alır.");
            dragonDmg.clear();
        }
        save();
    }

    // ======================= ejderha =======================
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDragonHit(EntityDamageByEntityEvent e) {
        Entity t = e.getEntity() instanceof ComplexEntityPart part ? part.getParent() : e.getEntity();
        if (!(t instanceof EnderDragon) || !smp(t.getWorld())) return;
        Player p = e.getDamager() instanceof Player x ? x
                : e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player x ? x : null;
        if (p != null) dragonDmg.merge(p.getUniqueId(), e.getFinalDamage(), Double::sum);
    }

    @EventHandler
    public void onDragonDeath(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof EnderDragon) || !smp(e.getEntity().getWorld())) return;
        List<Map.Entry<UUID, Double>> l = new ArrayList<>(dragonDmg.entrySet());
        l.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        dragonDmg.clear();
        if (l.isEmpty()) return;
        double total = l.stream().mapToDouble(Map.Entry::getValue).sum();
        plugin.broadcast(InventoryManager.SMP, pre() + "§5§l🐉 Ender Ejderhası öldürüldü! §dEn çok hasar: §f" + plugin.store().name(l.get(0).getKey()));
        for (int i = 0; i < l.size(); i++) {
            UUID id = l.get(i).getKey();
            double pct = 100 * l.get(i).getValue() / total;
            if (i > 0 && pct < 3) continue;
            double coins = i == 0 ? plugin.getConfig().getDouble("smp.dragon.top-coins", 25000) : plugin.getConfig().getDouble("smp.dragon.coins", 5000);
            String key = i == 0 ? plugin.getConfig().getString("smp.dragon.top-key", "ejder") : plugin.getConfig().getString("smp.dragon.key", "kasif");
            plugin.store().deposit(id, InventoryManager.SMP, coins);
            if (key != null && !key.isEmpty()) plugin.giveKey(id, InventoryManager.SMP, key, 1);
            Player p = plugin.in(InventoryManager.SMP, id);
            if (p != null) p.sendMessage(pre() + "§dEjderha ödülün: §6+" + PisanCore.fmt(coins) + " Coin §8+ §e1 anahtar §7(%" + Math.round(pct) + " hasar)");
        }
        if (plugin.clans() != null) plugin.clans().addPoints(InventoryManager.SMP, l.get(0).getKey(), plugin.getConfig().getLong("clans.points.dragon", 50));
    }
}
