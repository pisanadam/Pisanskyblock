package com.pisan.bots;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;

/** Sunucu dukkaninin alis fiyatlari (EconomyShopGUI dosyalarindan). Botlar bloklarini herkes gibi parayla alir. */
final class Shop {
    private final Map<Material, Double> buy = new EnumMap<>(Material.class);
    private static final Set<String> PLAIN = Set.of("material", "buy", "sell", "stack-size", "slot", "hidden");

    /** SMP'nin fiyat carpani (PisanCore mod-fiyat.yml). */
    java.util.function.ToDoubleFunction<Material> rate;

    void load(File dir) { buy.clear(); walk(dir); }
    private void walk(File d) {
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) if (f.isDirectory()) walk(f); else if (f.getName().endsWith(".yml")) read(f);
    }
    private void read(File f) {
        ConfigurationSection pages = YamlConfiguration.loadConfiguration(f).getConfigurationSection("pages");
        if (pages == null) return;
        for (String pg : pages.getKeys(false)) {
            ConfigurationSection items = pages.getConfigurationSection(pg + ".items");
            if (items != null) for (String k : items.getKeys(false)) {
                ConfigurationSection it = items.getConfigurationSection(k);
                if (it == null || !PLAIN.containsAll(it.getKeys(false))) continue;
                Material m = Material.matchMaterial(it.getString("material", "")); double b = it.getDouble("buy", -1);
                if (m != null && b > 0) buy.merge(m, b / Math.max(1, it.getInt("stack-size", 1)), Math::min);
            }
        }
    }
    /** Birim fiyat; satilmiyorsa -1. */
    double price(Material m) { Double v = buy.get(m); return v == null ? -1 : v * (rate == null ? 1 : rate.applyAsDouble(m)); }
    int size() { return buy.size(); }
}
