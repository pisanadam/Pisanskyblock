package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Gunluk (3) ve haftalik (3) gorevler (/gorevler). Skyblock ve SMP gorevleri ayridir (quests.yml: <uuid> = Skyblock, <uuid>.smp = SMP).
 * Tamamlaninca odul (coin + anahtar) otomatik verilir.
 */
public final class QuestManager implements Listener, CommandExecutor, TabCompleter {

    enum Kind { KAZ, CEVHER, ODUN, OLDUR, HASAT, BALIK }

    private static final class Quest { Kind kind; int target, progress; double coins; String key; boolean done; }
    private static final class Data { String day = "", week = ""; final List<Quest> daily = new ArrayList<>(), weekly = new ArrayList<>(); }

    // sadece elle konulani takip edilen bloklar (SkillManager.isPlaced)
    private static final Set<Material> STONE = EnumSet.of(Material.STONE, Material.COBBLESTONE, Material.DEEPSLATE,
            Material.COBBLED_DEEPSLATE, Material.NETHERRACK, Material.END_STONE);
    private static final Set<Material> CROPS = EnumSet.of(Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS,
            Material.NETHER_WART, Material.MELON, Material.PUMPKIN, Material.COCOA, Material.SWEET_BERRY_BUSH);

    private final PisanCore plugin;
    private final File file;
    private final Map<String, Data> data = new HashMap<>();
    private boolean dirty;

    public QuestManager(PisanCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "quests.yml");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }

    private static String text(Kind k) {
        return switch (k) {
            case KAZ -> "Taş kaz"; case CEVHER -> "Cevher kaz"; case ODUN -> "Odun kes";
            case OLDUR -> "Düşman yaratık öldür"; case HASAT -> "Olgun ekin hasat et"; case BALIK -> "Balık tut";
        };
    }

    private static Material icon(Kind k) {
        return switch (k) {
            case KAZ -> Material.COBBLESTONE; case CEVHER -> Material.DIAMOND_ORE; case ODUN -> Material.OAK_LOG;
            case OLDUR -> Material.IRON_SWORD; case HASAT -> Material.WHEAT; case BALIK -> Material.FISHING_ROD;
        };
    }

    // ======================= kayit =======================
    public void load() {
        data.clear();
        if (file.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            for (String u : y.getKeys(false)) {
                for (String k : List.of(u, u + ".smp")) {
                    ConfigurationSection s = y.getConfigurationSection(k);
                    if (s == null || !s.isSet("day")) continue;
                    Data d = new Data();
                    d.day = s.getString("day", ""); d.week = s.getString("week", "");
                    readList(s, "daily", d.daily); readList(s, "weekly", d.weekly);
                    data.put(k, d);
                }
            }
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::save, 1200L, 1200L);
    }

    private static void readList(ConfigurationSection s, String k, List<Quest> out) {
        for (Map<?, ?> m : s.getMapList(k)) {
            Quest q = new Quest();
            try { q.kind = Kind.valueOf(String.valueOf(m.get("kind"))); } catch (IllegalArgumentException ex) { continue; }
            q.target = ((Number) m.get("target")).intValue(); q.progress = ((Number) m.get("progress")).intValue();
            q.coins = ((Number) m.get("coins")).doubleValue(); q.key = m.get("key") == null ? null : String.valueOf(m.get("key"));
            q.done = Boolean.TRUE.equals(m.get("done"));
            out.add(q);
        }
    }

    public synchronized void save() {
        if (!dirty) return;
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        for (var e : data.entrySet()) {
            String u = e.getKey();
            y.set(u + ".day", e.getValue().day); y.set(u + ".week", e.getValue().week);
            y.set(u + ".daily", write(e.getValue().daily)); y.set(u + ".weekly", write(e.getValue().weekly));
        }
        try { plugin.getDataFolder().mkdirs(); Util.save(y, file); } catch (IOException ex) { plugin.getLogger().severe("quests.yml: " + ex.getMessage()); }
    }

    private static List<Map<String, Object>> write(List<Quest> l) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Quest q : l) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("kind", q.kind.name()); m.put("target", q.target); m.put("progress", q.progress);
            m.put("coins", q.coins); if (q.key != null) m.put("key", q.key); m.put("done", q.done);
            out.add(m);
        }
        return out;
    }

    // ======================= gorev uretimi =======================
    private synchronized Data get(UUID id) {
        Data d = data.computeIfAbsent(InventoryManager.SMP.equals(plugin.store().mode(id)) ? id + ".smp" : id.toString(), k -> new Data());
        LocalDate now = LocalDate.now(Util.TZ);
        String day = now.toString(), week = now.get(IsoFields.WEEK_BASED_YEAR) + "-W" + now.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        if (!day.equals(d.day)) { d.day = day; d.daily.clear(); d.daily.addAll(roll("quests.daily")); dirty = true; }
        if (!week.equals(d.week)) { d.week = week; d.weekly.clear(); d.weekly.addAll(roll("quests.weekly")); dirty = true; }
        return d;
    }

    private List<Quest> roll(String path) {
        ConfigurationSection cs = plugin.getConfig().getConfigurationSection(path);
        List<Quest> out = new ArrayList<>();
        if (cs == null) return out;
        List<String> kinds = new ArrayList<>(cs.getConfigurationSection("pool").getKeys(false));
        Collections.shuffle(kinds);
        int n = cs.getInt("count", 3);
        for (String k : kinds) {
            if (out.size() >= n) break;
            ConfigurationSection q = cs.getConfigurationSection("pool." + k);
            Quest x = new Quest();
            try { x.kind = Kind.valueOf(k.toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException ex) { continue; }
            List<Integer> range = q.getIntegerList("amount");
            int lo = range.isEmpty() ? 10 : range.get(0), hi = range.size() > 1 ? range.get(1) : lo;
            x.target = ThreadLocalRandom.current().nextInt(lo, hi + 1);
            x.target = Math.max(1, Math.round(x.target / 5f) * 5);
            x.coins = Math.round(q.getDouble("coins-per", 1) * x.target);
            x.key = cs.getString("key");
            out.add(x);
        }
        return out;
    }

    // ======================= ilerleme =======================
    private void progress(Player p, Kind k) {
        Data d = get(p.getUniqueId());
        for (List<Quest> l : List.of(d.daily, d.weekly)) for (Quest q : l) {
            if (q.kind != k || q.done) continue;
            q.progress++;
            dirty = true;
            if (q.progress >= q.target) complete(p, q, l == d.weekly);
            else if (q.progress % 25 == 0) p.sendActionBar(PisanCore.color("&aGörev: &f" + text(k) + " &7" + q.progress + "/" + q.target));
        }
    }

    private void complete(Player p, Quest q, boolean weekly) {
        q.done = true;
        plugin.store().deposit(p.getUniqueId(), q.coins);
        if (q.key != null) plugin.giveKey(p.getUniqueId(), q.key, 1);
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);
        p.sendMessage(pre() + "§a" + (weekly ? "Haftalık" : "Günlük") + " görev tamamlandı: §f" + text(q.kind) + " " + q.target
                + " §8» §6+" + PisanCore.fmt(q.coins) + " Coin" + (q.key == null ? "" : " §8+ §e1 anahtar"));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() != org.bukkit.GameMode.SURVIVAL || plugin.lobbyWorld(p.getWorld())) return;
        Block b = e.getBlock(); Material m = b.getType();
        Kind k = null;
        if (STONE.contains(m)) k = Kind.KAZ;
        else if (m.name().endsWith("_ORE") || m == Material.ANCIENT_DEBRIS) k = Kind.CEVHER;
        else if (m.name().endsWith("_LOG") || m.name().endsWith("_STEM")) k = Kind.ODUN;
        else if (CROPS.contains(m)) {
            if (b.getBlockData() instanceof Ageable a && a.getAge() < a.getMaximumAge()) return;
            k = Kind.HASAT;
        }
        if (k == null || plugin.skills().isPlaced(b)) return;
        progress(p, k);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent e) {
        Player k = e.getEntity().getKiller();
        if (k == null || !(e.getEntity() instanceof Enemy)) return;
        try { if (e.getEntity().getEntitySpawnReason() == org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.SPAWNER) return; }
        catch (Throwable ignored) { }
        progress(k, Kind.OLDUR);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH) progress(e.getPlayer(), Kind.BALIK);
    }

    // ======================= GUI =======================
    private static final class Menu implements InventoryHolder {
        Inventory inv; @Override public Inventory getInventory() { return inv; }
    }

    public void open(Player p) {
        Data d = get(p.getUniqueId());
        Menu h = new Menu();
        h.inv = Bukkit.createInventory(h, 36, PisanCore.color("&8" + InventoryManager.modeName(plugin.store().mode(p.getUniqueId())) + " Görevleri"));
        for (int i = 0; i < 36; i++) h.inv.setItem(i, Util.icon(Material.GRAY_STAINED_GLASS_PANE, " "));
        h.inv.setItem(4, Util.icon(Material.SUNFLOWER, "&e&lGünlük Görevler", "&7Her gün 00:00'da yenilenir"));
        h.inv.setItem(22, Util.icon(Material.NETHER_STAR, "&d&lHaftalık Görevler", "&7Her pazartesi yenilenir"));
        put(h.inv, d.daily, new int[]{11, 13, 15});
        put(h.inv, d.weekly, new int[]{29, 31, 33});
        p.openInventory(h.inv);
    }

    private void put(Inventory inv, List<Quest> l, int[] slots) {
        for (int i = 0; i < Math.min(l.size(), slots.length); i++) {
            Quest q = l.get(i);
            int pct = (int) (100.0 * Math.min(q.progress, q.target) / q.target);
            String bar = "&a" + "|".repeat(pct / 5) + "&7" + "|".repeat(20 - pct / 5);
            inv.setItem(slots[i], Util.icon(q.done ? Material.LIME_DYE : icon(q.kind), (q.done ? "&a✔ " : "&f") + text(q.kind) + " &7(" + q.target + ")",
                    "&7İlerleme: &f" + Math.min(q.progress, q.target) + "/" + q.target, bar,
                    "", "&7Ödül: &6" + PisanCore.fmt(q.coins) + " Coin" + (q.key == null ? "" : " &7+ &eanahtar"),
                    q.done ? "&a&lTAMAMLANDI" : ""));
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }

    @EventHandler
    public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (s instanceof Player p) open(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) { return List.of(); }
}
