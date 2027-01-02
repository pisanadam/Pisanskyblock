package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Ada yukseltmeleri (/adayukselt): ada siniri, jenerator cevher sansi, minyon limiti, ekip boyutu.
 * Seviyeler ada kimligine gore saklanir; sadece ada sahibi satin alabilir.
 */
public final class UpgradeManager implements Listener, CommandExecutor, TabCompleter {

    enum Type {
        SINIR("sinir", Material.GRASS_BLOCK, "&a&lAda Sınırı"),
        JENERATOR("jenerator", Material.DIAMOND_ORE, "&b&lJeneratör"),
        MINYON("minyon", Material.PLAYER_HEAD, "&e&lMinyon Limiti"),
        EKIP("ekip", Material.TOTEM_OF_UNDYING, "&d&lEkip Boyutu");
        final String key; final Material icon; final String title;
        Type(String key, Material icon, String title) { this.key = key; this.icon = icon; this.title = title; }
    }

    private final PisanCore plugin;
    private final File file;
    private final Map<String, Map<Type, Integer>> levels = new HashMap<>(); // ada id -> tur -> seviye

    public UpgradeManager(PisanCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "upgrades.yml");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private ConfigurationSection cfg(Type t) { return plugin.getConfig().getConfigurationSection("upgrades." + t.key); }
    private List<Double> costs(Type t) { return cfg(t) == null ? List.of() : cfg(t).getDoubleList("costs"); }
    private List<Double> values(Type t) { return cfg(t) == null ? List.of(0.0) : cfg(t).getDoubleList("values"); }
    private int max(Type t) { return costs(t).size(); }

    public void load() {
        levels.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String id : y.getKeys(false)) for (Type t : Type.values()) {
            int l = y.getInt(id + "." + t.key, 0);
            if (l > 0) levels.computeIfAbsent(id, k -> new EnumMap<>(Type.class)).put(t, l);
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (var e : levels.entrySet()) for (var t : e.getValue().entrySet()) y.set(e.getKey() + "." + t.getKey().key, t.getValue());
        try { plugin.getDataFolder().mkdirs(); Util.save(y, file); } catch (IOException ex) { plugin.getLogger().severe("upgrades.yml: " + ex.getMessage()); }
    }

    private int level(String island, Type t) {
        if (island == null) return 0;
        return levels.getOrDefault(island, Map.of()).getOrDefault(t, 0);
    }

    private double value(Type t, int lvl) {
        List<Double> v = values(t);
        return v.isEmpty() ? 0 : v.get(Math.max(0, Math.min(lvl, v.size() - 1)));
    }

    /** Jenerator cevher sansi carpani (konumdaki adaya gore). */
    public double generatorMult(Location l) {
        String id = IslandHook.islandIdAt(l);
        if (id == null) return 1.0;
        return value(Type.JENERATOR, level(id, Type.JENERATOR));
    }

    /** Oyuncunun adasindan gelen ek minyon hakki. */
    public int minionBonus(UUID player) { return (int) value(Type.MINYON, level(IslandHook.islandIdOf(player), Type.MINYON)); }

    // ======================= GUI =======================
    private static final class Menu implements InventoryHolder {
        Inventory inv; @Override public Inventory getInventory() { return inv; }
    }

    private static final int[] SLOTS = {10, 12, 14, 16};

    private String fmtValue(Type t, double v) {
        return switch (t) {
            case SINIR -> (int) (v * 2) + "x" + (int) (v * 2) + " blok";
            case JENERATOR -> "x" + v + " cevher şansı";
            case MINYON -> "+" + (int) v + " minyon";
            case EKIP -> (int) v + " üye";
        };
    }

    public void open(Player p) {
        String id = IslandHook.islandIdOf(p.getUniqueId());
        if (id == null) { p.sendMessage(pre() + "§cÖnce bir adan olmalı. §7(/is)"); return; }
        Menu h = new Menu();
        h.inv = Bukkit.createInventory(h, 27, PisanCore.color("&8Ada Yükseltmeleri"));
        for (int i = 0; i < 27; i++) h.inv.setItem(i, Util.icon(Material.GRAY_STAINED_GLASS_PANE, " "));
        boolean owner = IslandHook.isOwner(p.getUniqueId());
        Type[] ts = Type.values();
        for (int i = 0; i < ts.length; i++) {
            Type t = ts[i];
            int l = level(id, t), mx = max(t);
            List<String> lore = new ArrayList<>();
            lore.add("&7Seviye: &f" + l + "/" + mx);
            lore.add("&7Şu an: &f" + fmtValue(t, value(t, l)));
            if (l < mx) {
                lore.add("&7Sonraki: &a" + fmtValue(t, value(t, l + 1)));
                lore.add("&7Fiyat: &6" + PisanCore.fmt(costs(t).get(l)) + " Coin");
                lore.add("");
                lore.add(owner ? "&eTıkla » Yükselt" : "&cSadece ada sahibi yükseltebilir");
            } else lore.add("&a&lMAKSİMUM");
            h.inv.setItem(SLOTS[i], Util.icon(t.icon, t.title, lore));
        }
        p.openInventory(h.inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu) || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;
        int idx = -1;
        for (int i = 0; i < SLOTS.length; i++) if (SLOTS[i] == e.getRawSlot()) idx = i;
        if (idx < 0) return;
        Type t = Type.values()[idx];
        String id = IslandHook.islandIdOf(p.getUniqueId());
        if (id == null) return;
        if (!IslandHook.isOwner(p.getUniqueId())) { p.sendMessage(pre() + "§cSadece ada sahibi yükseltebilir."); return; }
        int l = level(id, t);
        if (l >= max(t)) return;
        double cost = costs(t).get(l);
        if (!plugin.store().withdraw(p.getUniqueId(), InventoryManager.SKY, cost)) { p.sendMessage(pre() + "§cSkyblock cüzdanında yeterli Coin yok. §7(" + PisanCore.fmt(cost) + ")"); return; }
        int nl = l + 1;
        boolean ok = switch (t) {
            case SINIR -> IslandHook.setProtectionRange(p.getUniqueId(), (int) value(t, nl));
            case EKIP -> IslandHook.setMaxMembers(p.getUniqueId(), (int) value(t, nl));
            default -> true;
        };
        if (!ok) { plugin.store().deposit(p.getUniqueId(), InventoryManager.SKY, cost); p.sendMessage(pre() + "§cYükseltme uygulanamadı, para iade edildi."); return; }
        levels.computeIfAbsent(id, k -> new EnumMap<>(Type.class)).put(t, nl);
        save();
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.7f, 1.3f);
        p.sendMessage(pre() + "§a" + PisanCore.color(t.title) + " §aseviye " + nl + "! §7(" + fmtValue(t, value(t, nl)) + ")");
        open(p);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Sadece oyuncular."); return true; }
        open(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) { return List.of(); }
}
