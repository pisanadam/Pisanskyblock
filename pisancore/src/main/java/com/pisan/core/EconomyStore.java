package com.pisan.core;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Skyblock ve SMP icin ayri cuzdanlar. Mod verilmezse oyuncunun son bulundugu modun cuzdani kullanilir
 * (InventoryManager mod degisiminde setMode cagirir), boylece Vault kullanan pluginler de dogru cuzdana gider.
 * balances.yml: <uuid>.balance = Skyblock (eski kayitlar), <uuid>.smp = SMP, <uuid>.mode = son mod.
 */
public final class EconomyStore {
    private static final String SKY = InventoryManager.SKY, SMP = InventoryManager.SMP;

    private final PisanCore plugin;
    private final File file;
    private final Map<UUID, Double> sky = new ConcurrentHashMap<>(), smp = new ConcurrentHashMap<>();
    private final Map<UUID, String> modes = new ConcurrentHashMap<>();
    private final Map<UUID, String> names = new ConcurrentHashMap<>();
    private volatile boolean dirty;

    public EconomyStore(PisanCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "balances.yml");
    }

    private Map<UUID, Double> wallet(String mode) { return SMP.equals(mode) ? smp : sky; }

    /** Oyuncunun cuzdan modu ("sky" / "smp"); cevrimdisi oyuncuda son bulundugu mod. */
    public String mode(UUID id) { return modes.getOrDefault(id, SKY); }
    public void setMode(UUID id, String mode) { if (!mode.equals(modes.put(id, mode))) dirty = true; }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            try {
                UUID id = UUID.fromString(k);
                if (y.isSet(k + ".balance")) sky.put(id, money(y.getDouble(k + ".balance")));
                if (y.isSet(k + ".smp")) smp.put(id, money(y.getDouble(k + ".smp")));
                String m = y.getString(k + ".mode"), n = y.getString(k + ".name");
                if (m != null) modes.put(id, m);
                if (n != null) names.put(id, n);
            } catch (IllegalArgumentException ignored) { }
        }
    }

    private static double money(double v) { return Double.isFinite(v) ? Math.max(0, v) : 0; }

    private synchronized void write() {
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        sky.forEach((id, v) -> y.set(id + ".balance", v));
        smp.forEach((id, v) -> y.set(id + ".smp", v));
        modes.forEach((id, v) -> y.set(id + ".mode", v));
        names.forEach((id, v) -> y.set(id + ".name", v));
        try {
            plugin.getDataFolder().mkdirs();
            Util.save(y, file);
        } catch (IOException ex) {
            dirty = true;
            plugin.getLogger().severe("balances.yml kaydedilemedi: " + ex.getMessage());
        }
    }

    public void saveAsync() { if (dirty) write(); }
    public void saveSync() { write(); }

    public double starting(String mode) {
        return SMP.equals(mode) ? plugin.getConfig().getDouble("economy.smp-starting-balance", 1000)
                : plugin.getConfig().getDouble("economy.starting-balance", 500);
    }

    public boolean has(UUID id) { return sky.containsKey(id); }

    public void create(UUID id, String name) {
        sky.putIfAbsent(id, starting(SKY));
        smp.putIfAbsent(id, starting(SMP));
        if (name != null) names.put(id, name);
        dirty = true;
    }

    public void setName(UUID id, String name) { if (name != null) { names.put(id, name); dirty = true; } }

    public double get(UUID id) { return get(id, mode(id)); }
    public double get(UUID id, String mode) { return wallet(mode).getOrDefault(id, 0.0); }

    public void set(UUID id, double v) { set(id, mode(id), v); }
    public void set(UUID id, String mode, double v) {
        if (!Double.isFinite(v)) { plugin.getLogger().warning("Gecersiz bakiye reddedildi: " + name(id) + " " + v); return; }
        wallet(mode).put(id, Math.max(0, v)); dirty = true;
    }

    public boolean withdraw(UUID id, double amt) { return withdraw(id, mode(id), amt); }
    public synchronized boolean withdraw(UUID id, String mode, double amt) {
        double cur = get(id, mode);
        if (!(amt >= 0 && cur >= amt)) return false; // NaN da reddedilir
        set(id, mode, cur - amt);
        return true;
    }

    public void deposit(UUID id, double amt) { deposit(id, mode(id), amt); }
    public synchronized void deposit(UUID id, String mode, double amt) {
        if (!(amt >= 0 && Double.isFinite(amt))) return;
        wallet(mode).putIfAbsent(id, starting(mode));
        set(id, mode, get(id, mode) + amt);
    }

    public List<Map.Entry<UUID, Double>> top(String mode, int n) {
        List<Map.Entry<UUID, Double>> l = new ArrayList<>(wallet(mode).entrySet());
        l.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        return l.subList(0, Math.min(n, l.size()));
    }

    public String name(UUID id) { return names.getOrDefault(id, id.toString().substring(0, 8)); }
}
