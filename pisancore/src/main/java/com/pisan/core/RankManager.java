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
 * Ayricaliklar: sohbet etiketi, gunluk odul carpani, ek minyon hakki, SMP'de ev sayisi.
 * Skyblock ve SMP rutbeleri ve oynama sureleri ayridir. ranks.yml: <uuid> = Skyblock rutbesi,
 * smp.<uuid> = SMP rutbesi, smp-play.<uuid> = SMP'de gecen saniye (Skyblock suresi = toplam - SMP).
 */
public final class RankManager implements Listener, CommandExecutor, TabCompleter {

    public record Rank(String id, String prefix, Material icon, double hours, double cost, int homes, int minions, double dailyMult,
                       double keyMult, double keyUp) { }

    private final PisanCore plugin;
    private final File file;
    private final List<Rank> ranks = new ArrayList<>();
    private final Map<UUID, String> sky = new ConcurrentHashMap<>(), smp = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> smpPlay = new ConcurrentHashMap<>();
    private boolean dirty;

    public RankManager(PisanCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "ranks.yml");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }

    private static final int TICK_SEC = 5;

    /** SMP modunda gecen sureyi sayar. */
    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers())
                if (isSmp(plugin.store().mode(p.getUniqueId()))) { smpPlay.merge(p.getUniqueId(), TICK_SEC, Integer::sum); dirty = true; }
        }, TICK_SEC * 20L, TICK_SEC * 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> { if (dirty) save(); }, 6000L, 6000L);
    }

    private static boolean isSmp(String mode) { return InventoryManager.SMP.equals(mode); }
    private Map<UUID, String> data(String mode) { return isSmp(mode) ? smp : sky; }
    private String mode(UUID id) { return plugin.store().mode(id); }

    public void load() {
        if (dirty) save(); // reload: sayilan sure kaybolmasin
        ranks.clear();
        ConfigurationSection cs = plugin.getConfig().getConfigurationSection("ranks");
        if (cs != null) for (String id : cs.getKeys(false)) {
            ConfigurationSection r = cs.getConfigurationSection(id);
            Material icon = Material.matchMaterial(r.getString("icon", "PAPER"));
            ranks.add(new Rank(id, r.getString("prefix", "&7[" + id + "]"), icon == null ? Material.PAPER : icon,
                    r.getDouble("hours"), r.getDouble("cost"), r.getInt("homes", 3), r.getInt("minions", 0), r.getDouble("daily-mult", 1.0),
                    r.getDouble("key-mult") <= 0 ? 1 : r.getDouble("key-mult"), r.getDouble("key-up"))); // dosyada yoksa jar icindeki varsayilan
        }
        if (ranks.isEmpty()) ranks.add(new Rank("caylak", "&7[Çaylak]", Material.WOODEN_SWORD, 0, 0, 3, 0, 1.0, 1.0, 0));
        sky.clear(); smp.clear(); smpPlay.clear();
        if (file.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            for (String k : y.getKeys(false)) try { sky.put(UUID.fromString(k), y.getString(k)); } catch (IllegalArgumentException ignored) { }
            ConfigurationSection r = y.getConfigurationSection("smp"), t = y.getConfigurationSection("smp-play");
            if (r != null) for (String k : r.getKeys(false)) smp.put(UUID.fromString(k), r.getString(k));
            if (t != null) for (String k : t.getKeys(false)) smpPlay.put(UUID.fromString(k), t.getInt(k));
        }
    }

    void save() {
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        sky.forEach((id, r) -> y.set(id.toString(), r));
        smp.forEach((id, r) -> y.set("smp." + id, r));
        smpPlay.forEach((id, t) -> y.set("smp-play." + id, t));
        try { plugin.getDataFolder().mkdirs(); Util.save(y, file); } catch (IOException ex) { plugin.getLogger().severe("ranks.yml: " + ex.getMessage()); }
    }

    private int index(UUID id, String mode) {
        String r = data(mode).get(id);
        for (int i = 0; i < ranks.size(); i++) if (ranks.get(i).id().equals(r)) return i;
        return 0;
    }

    public Rank rank(UUID id) { return rank(id, mode(id)); }
    public Rank rank(UUID id, String mode) { return ranks.get(index(id, mode)); }
    public String prefix(UUID id) { return rank(id).prefix(); }
    String prefixOf(String id) { for (Rank r : ranks) if (r.id().equals(id)) return r.prefix(); return id; }
    /** Oyuncu iki moddan birinde bu rutbeye (ya da ustune) ulasmis mi. */
    boolean reached(UUID id, String rank) {
        for (int i = 0; i < ranks.size(); i++) if (ranks.get(i).id().equals(rank)) return Math.max(index(id, InventoryManager.SKY), index(id, InventoryManager.SMP)) >= i;
        return false;
    }
    /** Evler sadece SMP'de; minyonlar her modda o modun rutbesine gore. */
    public int homes(UUID id) { return rank(id, InventoryManager.SMP).homes(); }
    public int minionBonus(UUID id, String mode) { return rank(id, mode).minions(); }
    public double dailyMult(UUID id) { return rank(id).dailyMult(); }
    /** Oyuncunun buldugu anahtarlar icin: sans carpani ve anahtarin bir ust kasaninkine donusme ihtimali (%). Minyonlari da sahibinin rutbesini kullanir. */
    public double keyMult(UUID id, String mode) { return rank(id, mode).keyMult(); }
    public double keyUp(UUID id, String mode) { return rank(id, mode).keyUp(); }

    /** Oyuncunun o modda oynadigi saat. */
    public double hours(OfflinePlayer p, String mode) {
        double s = smpPlay.getOrDefault(p.getUniqueId(), 0) / 3600.0;
        if (isSmp(mode)) return s;
        try { return Math.max(0, p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20.0 / 3600.0 - s); } catch (Throwable t) { return 0; }
    }

    // ======================= GUI =======================
    private static final class Menu implements InventoryHolder {
        Inventory inv; @Override public Inventory getInventory() { return inv; }
    }

    public void open(Player p) {
        Menu h = new Menu();
        String mode = mode(p.getUniqueId());
        int rows = Math.min(6, Math.max(3, (ranks.size() + 8) / 9 + 2));
        h.inv = Bukkit.createInventory(h, rows * 9, PisanCore.color("&8" + InventoryManager.modeName(mode) + " Rütbeleri"));
        int cur = index(p.getUniqueId(), mode);
        double hrs = hours(p, mode);
        int start = 9 + Math.max(0, (9 - ranks.size()) / 2);
        for (int i = 0; i < ranks.size(); i++) {
            Rank r = ranks.get(i);
            List<String> lore = new ArrayList<>();
            lore.add("&7Oynama süresi: &f" + (int) r.hours() + " saat " + (hrs >= r.hours() ? "&a✔" : "&c✘ &7(" + String.format(Locale.ROOT, "%.1f", hrs) + ")"));
            lore.add("&7Fiyat: &6" + PisanCore.fmt(r.cost()) + " Coin");
            lore.add("");
            lore.add("&eAyrıcalıklar:");
            if (isSmp(mode)) lore.add(" &7• SMP ev hakkı: &f" + r.homes());
            if (r.minions() > 0) lore.add(" &7• Ek minyon hakkı: &f+" + r.minions());
            lore.add(" &7• Günlük ödül: &fx" + r.dailyMult());
            if (r.keyMult() != 1) lore.add(" &7• Anahtar bulma şansı: &fx" + r.keyMult());
            if (r.keyUp() > 0) lore.add(" &7• Anahtarın bir üst kasaya çıkma şansı: &f%" + PisanCore.fmt(r.keyUp()));
            lore.add("");
            if (i < cur) lore.add("&8Geçildi");
            else if (i == cur) lore.add("&a&lŞU ANKİ RÜTBEN");
            else if (i == cur + 1) lore.add(hrs >= r.hours() ? "&eTıkla » Satın al" : "&cDaha fazla oynamalısın");
            else lore.add("&8Önce önceki rütbeyi al");
            h.inv.setItem(start + i, Util.icon(i <= cur ? r.icon() : (i == cur + 1 ? r.icon() : Material.GRAY_DYE), r.prefix(), lore));
        }
        h.inv.setItem(rows * 9 - 5, Util.icon(Material.CLOCK, "&e" + InventoryManager.modeName(mode) + " oynama süren", "&f" + String.format(Locale.ROOT, "%.1f", hrs) + " saat"));
        p.openInventory(h.inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu) || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getInventory()) return;
        String mode = mode(p.getUniqueId());
        int cur = index(p.getUniqueId(), mode);
        int start = 9 + Math.max(0, (9 - ranks.size()) / 2);
        int i = e.getRawSlot() - start;
        if (i != cur + 1 || i >= ranks.size()) return;
        Rank r = ranks.get(i);
        if (hours(p, mode) < r.hours()) { p.sendMessage(pre() + "§cBu rütbe için §f" + (int) r.hours() + " saat §coynamalısın."); return; }
        if (!plugin.store().withdraw(p.getUniqueId(), mode, r.cost())) { p.sendMessage(pre() + "§cYeterli Coin yok. §7(" + PisanCore.fmt(r.cost()) + ")"); return; }
        data(mode).put(p.getUniqueId(), r.id());
        save();
        p.closeInventory();
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
        plugin.broadcast(mode, pre() + "§6" + p.getName() + " §erütbesini yükseltti: " + PisanCore.color(r.prefix()));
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
            String mode = a.length >= 4 ? InventoryManager.parseMode(a[3]) : mode(t.getUniqueId());
            if (mode == null) { s.sendMessage(pre() + "§cMod: sky veya smp"); return true; }
            data(mode).put(t.getUniqueId(), r.id());
            save();
            s.sendMessage(pre() + "§a" + t.getName() + " " + InventoryManager.modeName(mode) + " rütbesi: " + PisanCore.color(r.prefix()));
            return true;
        }
        if (!(s instanceof Player p)) { s.sendMessage("/rutbe ver <oyuncu> <rutbe> [sky|smp]"); return true; }
        open(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("pisancore.admin")) return List.of();
        if (a.length == 1) return List.of("ver");
        if (a.length == 4) return List.of("sky", "smp");
        if (a.length == 3) return ranks.stream().map(Rank::id).toList();
        return null;
    }
}
