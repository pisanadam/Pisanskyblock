package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.Statistic;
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
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rutbeler: oynama suresi sarti + coin ile yukseltilir (/rutbe).
 * Ayricaliklar: sohbet etiketi, SMP ev sayisi, ek minyon hakki, gunluk odul carpani.
 */
public final class RankManager implements Listener, CommandExecutor, TabCompleter {

    public record Rank(String id, String prefix, Material icon, double hours, double cost, int homes, int minions, double dailyMult) { }

    private final PisanCore plugin;
    private final File file;
    private final List<Rank> ranks = new ArrayList<>();
    private final Map<UUID, String> data = new ConcurrentHashMap<>();

    public RankManager(PisanCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "ranks.yml");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }

    public void load() {
        ranks.clear();
        ConfigurationSection cs = plugin.getConfig().getConfigurationSection("ranks");
        if (cs != null) for (String id : cs.getKeys(false)) {
            ConfigurationSection r = cs.getConfigurationSection(id);
            Material icon = Material.matchMaterial(r.getString("icon", "PAPER"));
            ranks.add(new Rank(id, r.getString("prefix", "&7[" + id + "]"), icon == null ? Material.PAPER : icon,
                    r.getDouble("hours"), r.getDouble("cost"), r.getInt("homes", 3), r.getInt("minions", 0), r.getDouble("daily-mult", 1.0)));
        }
        if (ranks.isEmpty()) ranks.add(new Rank("caylak", "&7[Çaylak]", Material.WOODEN_SWORD, 0, 0, 3, 0, 1.0));
        data.clear();
        if (file.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            for (String k : y.getKeys(false)) try { data.put(UUID.fromString(k), y.getString(k)); } catch (IllegalArgumentException ignored) { }
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (var e : data.entrySet()) y.set(e.getKey().toString(), e.getValue());
        try { plugin.getDataFolder().mkdirs(); y.save(file); } catch (IOException ex) { plugin.getLogger().severe("ranks.yml: " + ex.getMessage()); }
    }

    private int index(UUID id) {
        String r = data.get(id);
        for (int i = 0; i < ranks.size(); i++) if (ranks.get(i).id().equals(r)) return i;
        return 0;
    }

    public Rank rank(UUID id) { return ranks.get(index(id)); }
    public String prefix(UUID id) { return rank(id).prefix(); }
    public int homes(UUID id) { return rank(id).homes(); }
    public int minionBonus(UUID id) { return rank(id).minions(); }
    public double dailyMult(UUID id) { return rank(id).dailyMult(); }

    public static double hours(OfflinePlayer p) {
        try { return p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20.0 / 3600.0; } catch (Throwable t) { return 0; }
    }

    // ======================= GUI =======================
    private static final class Menu implements InventoryHolder {
        Inventory inv; @Override public Inventory getInventory() { return inv; }
    }

    public void open(Player p) {
        Menu h = new Menu();
        int rows = Math.min(6, Math.max(3, (ranks.size() + 8) / 9 + 2));
        h.inv = Bukkit.createInventory(h, rows * 9, PisanCore.color("&8Rütbeler"));
        int cur = index(p.getUniqueId());
        double hrs = hours(p);
        int start = 9 + Math.max(0, (9 - ranks.size()) / 2);
        for (int i = 0; i < ranks.size(); i++) {
            Rank r = ranks.get(i);
            List<String> lore = new ArrayList<>();
            lore.add("&7Oynama süresi: &f" + (int) r.hours() + " saat " + (hrs >= r.hours() ? "&a✔" : "&c✘ &7(" + String.format(Locale.ROOT, "%.1f", hrs) + ")"));
            lore.add("&7Fiyat: &6" + PisanCore.fmt(r.cost()) + " Coin");
            lore.add("");
            lore.add("&eAyrıcalıklar:");
            lore.add(" &7• SMP ev hakkı: &f" + r.homes());
            if (r.minions() > 0) lore.add(" &7• Ek minyon hakkı: &f+" + r.minions());
            lore.add(" &7• Günlük ödül: &fx" + r.dailyMult());
            lore.add("");
            if (i < cur) lore.add("&8Geçildi");
            else if (i == cur) lore.add("&a&lŞU ANKİ RÜTBEN");
            else if (i == cur + 1) lore.add(hrs >= r.hours() ? "&eTıkla » Satın al" : "&cDaha fazla oynamalısın");
            else lore.add("&8Önce önceki rütbeyi al");
            h.inv.setItem(start + i, Util.icon(i <= cur ? r.icon() : (i == cur + 1 ? r.icon() : Material.GRAY_DYE), r.prefix(), lore));
        }
        h.inv.setItem(rows * 9 - 5, Util.icon(Material.CLOCK, "&eOynama süren", "&f" + String.format(Locale.ROOT, "%.1f", hrs) + " saat"));
        p.openInventory(h.inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu) || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;
        int cur = index(p.getUniqueId());
        int start = 9 + Math.max(0, (9 - ranks.size()) / 2);
        int i = e.getRawSlot() - start;
        if (i != cur + 1 || i >= ranks.size()) return;
        Rank r = ranks.get(i);
        if (hours(p) < r.hours()) { p.sendMessage(pre() + "§cBu rütbe için §f" + (int) r.hours() + " saat §coynamalısın."); return; }
        if (!plugin.store().withdraw(p.getUniqueId(), r.cost())) { p.sendMessage(pre() + "§cYeterli Coin yok. §7(" + PisanCore.fmt(r.cost()) + ")"); return; }
        data.put(p.getUniqueId(), r.id());
        save();
        p.closeInventory();
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
        Bukkit.broadcastMessage(pre() + "§6" + p.getName() + " §erütbesini yükseltti: " + PisanCore.color(r.prefix()));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }

    // ======================= komut =======================
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length >= 3 && a[0].equalsIgnoreCase("ver") && s.hasPermission("pisancore.admin")) {
            OfflinePlayer t = Bukkit.getOfflinePlayer(a[1]);
            Rank r = ranks.stream().filter(x -> x.id().equalsIgnoreCase(a[2])).findFirst().orElse(null);
            if (r == null) { s.sendMessage(pre() + "§cRütbe yok. " + ranks.stream().map(Rank::id).toList()); return true; }
            data.put(t.getUniqueId(), r.id());
            save();
            s.sendMessage(pre() + "§a" + t.getName() + " rütbesi: " + PisanCore.color(r.prefix()));
            return true;
        }
        if (!(s instanceof Player p)) { s.sendMessage("/rutbe ver <oyuncu> <rutbe>"); return true; }
        open(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("pisancore.admin")) return List.of();
        if (a.length == 1) return List.of("ver");
        if (a.length == 3) return ranks.stream().map(Rank::id).toList();
        return null;
    }
}
