package com.pisan.core;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.boss.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * SMP kralliklari (/krallik): bolge alma, hazine, gelir, ittifak ve savas.
 * Dunya WorldMap'teki 6400 bolgeye ayrilir (4'u bir buyuk bolge; config'teki fiyat ve sinirlar 4 bolge icindir); bolgeler haritadan (/harita) ya da /krallik al ile alinir.
 * Savasta dusman bolgesinde durarak bolge ele gecirilir; baskent dusunce savas biter.
 */
public final class KingdomManager implements Listener, CommandExecutor, TabCompleter {

    record Paint(String name, int rgb, String code) { }
    static final List<Paint> PAINTS = List.of(
            new Paint("kirmizi", 0xd32f2f, "§c"), new Paint("mavi", 0x2f5fd3, "§9"), new Paint("sari", 0xf2c81e, "§e"), new Paint("mor", 0x8e35c9, "§5"),
            new Paint("turuncu", 0xf07a1a, "§6"), new Paint("turkuaz", 0x17b3b3, "§3"), new Paint("pembe", 0xee6fb4, "§d"), new Paint("yesil", 0x1e7a2e, "§2"),
            new Paint("bordo", 0x7a1230, "§4"), new Paint("lacivert", 0x1b2a6b, "§1"), new Paint("siyah", 0x2b2b2b, "§8"), new Paint("beyaz", 0xf5f5f5, "§f"));

    static final class Kingdom {
        String name, tag; int paint; UUID king;
        final Set<UUID> officers = new LinkedHashSet<>(), members = new LinkedHashSet<>();
        final Set<Integer> land = new TreeSet<>(), marks = new TreeSet<>();
        final Set<String> allies = new TreeSet<>();
        double treasury; int capital = -1; long founded, shieldUntil; Location center;
        Paint color() { return PAINTS.get(Math.floorMod(paint, PAINTS.size())); }
        String title() { return color().code() + name; }
        boolean leads(UUID id) { return king.equals(id) || officers.contains(id); }
    }

    static final class War {
        Kingdom att, def; long start, end; int killsA, killsD; boolean announced;
        final Map<Integer, Double> progress = new HashMap<>();
        BossBar bar;
        Kingdom other(Kingdom k) { return k == att ? def : att; }
        boolean active() { return System.currentTimeMillis() >= start; }
    }

    private final PisanCore plugin;
    private final File file;
    private final Map<String, Kingdom> all = new LinkedHashMap<>();
    private final Map<UUID, Kingdom> byPlayer = new HashMap<>();
    private final Map<UUID, String> chatTags = new java.util.concurrent.ConcurrentHashMap<>(); // sohbet async
    private final Kingdom[] owner = new Kingdom[WorldMap.COUNT];
    private final List<War> wars = new ArrayList<>();
    private final Map<UUID, String> invites = new HashMap<>();
    private final Map<String, String> peace = new HashMap<>(), alliance = new HashMap<>(); // teklif eden -> hedef
    private final Map<UUID, Integer> lastProvince = new HashMap<>();
    private final Set<UUID> noBorder = new HashSet<>();
    private final Map<UUID, Long> confirm = new HashMap<>();
    private long nextIncome;
    private boolean started, dirty;
    private final NamespacedKey kingHeart = new NamespacedKey("pisancore", "kral_kalbi");

    public KingdomManager(PisanCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "kingdoms.yml");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private double cfg(String k, double d) { return plugin.getConfig().getDouble("kingdoms." + k, d); }
    private WorldMap map() { return plugin.worldMap(); }
    private static String key(String name) { return name.toLowerCase(Locale.ROOT); }
    private static String coin(double d) { return "§6" + PisanCore.fmt(Math.floor(d)) + " Coin"; }

    // ======================= sorgular =======================
    public Kingdom of(UUID id) { return byPlayer.get(id); }
    public Kingdom ownerOf(int province) { return province < 0 ? null : owner[province]; }
    public Collection<Kingdom> kingdoms() { return all.values(); }
    public War warOf(Kingdom k) { for (War w : wars) if (w.att == k || w.def == k) return w; return null; }
    /** Baslamis savasi (hazirlik sayilmaz), yoksa null. */
    War activeWar(UUID id) { Kingdom k = of(id); War w = k == null ? null : warOf(k); return w != null && w.active() ? w : null; }
    /** Burasi savasan iki kralliktan birinin topragi mi. */
    boolean field(War w, Location l) { Kingdom o = ownerOf(provinceAt(l)); return o != null && (o == w.att || o == w.def); }
    public boolean atWar(Kingdom a, Kingdom b) { War w = a == null ? null : warOf(a); return w != null && b != null && w.other(a) == b; }

    public int provinceAt(Location l) {
        if (!started || l == null || l.getWorld() == null || !l.getWorld().getName().equals(SmpManager.WORLD)) return -1;
        return map().provinceAt(l.getBlockX(), l.getBlockZ());
    }

    public boolean bossLand(int id) { return plugin.bossLands() != null && plugin.bossLands().byProvince(id) != null; }

    public String label(UUID id) { Kingdom k = byPlayer.get(id); return k == null ? "&8yok" : k.title() + " &7(" + k.land.size() + ")"; }
    public String chatTag(UUID id) { return chatTags.getOrDefault(id, ""); }

    /** Birim alan fiyati sabit: 4 bolgenin toplami, bir buyuk bolgenin fiyati eder. */
    public double claimCost(Kingdom k) { return Math.round(cfg("claim-cost", 3000) / WorldMap.PARTS * (1 + cfg("claim-cost-growth", 0.15) * (k.land.size() / WorldMap.PARTS))); }
    public int maxLand(Kingdom k) { return (int) (cfg("max-provinces-base", 5) + cfg("max-provinces-per-member", 5) * k.members.size()) * WorldMap.PARTS; }
    /** Bolgenin vergisi (k null olabilir); baskent ayrica iki tam buyuk bolge kadar getirir. */
    double income(Kingdom k, int id) { double t = map().terrain(id).income; return (t / WorldMap.PARTS + (k != null && k.capital == id ? t * 2 : 0)) * cfg("income-multiplier", 1); }
    public double income(Kingdom k) {
        double s = 0;
        for (int p : k.land) s += income(k, p);
        return Math.round(s);
    }

    // ======================= kayit =======================
    public void start() {
        if (file.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            int parts = y.getInt("parts", 1); // 1: bolgeler bolunmeden onceki kayit, her no 4 parcaya acilir
            if (parts != WorldMap.PARTS) { try { java.nio.file.Files.copy(file.toPath(), new File(file.getParentFile(), "kingdoms-bolunmeden.yml").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); } catch (IOException ex) { plugin.getLogger().warning("Krallik yedegi alinamadi: " + ex.getMessage()); } dirty = true; }
            ConfigurationSection ks = y.getConfigurationSection("kingdoms");
            if (ks != null) for (String n : ks.getKeys(false)) {
                ConfigurationSection s = ks.getConfigurationSection(n);
                Kingdom k = new Kingdom();
                k.name = s.getString("name", n); k.tag = s.getString("tag", "?"); k.paint = s.getInt("paint");
                k.king = UUID.fromString(s.getString("king"));
                for (String m : s.getStringList("members")) k.members.add(UUID.fromString(m));
                for (String m : s.getStringList("officers")) k.officers.add(UUID.fromString(m));
                for (int p : widen(s.getIntegerList("land"), parts)) if (p >= 0 && p < WorldMap.COUNT) { k.land.add(p); owner[p] = k; }
                k.marks.addAll(widen(s.getIntegerList("marks"), parts)); k.allies.addAll(s.getStringList("allies"));
                k.treasury = s.getDouble("treasury"); k.capital = s.getInt("capital", -1);
                k.founded = s.getLong("founded"); k.shieldUntil = s.getLong("shield");
                if (s.isSet("center")) k.center = Util.readLoc(s, "center");
                if (parts != WorldMap.PARTS && k.capital >= 0) { // baskent: merkezin durdugu parca, yoksa ortaya en yakini
                    int b = k.capital, c = k.center == null ? -1 : map().provinceAt(k.center.getBlockX(), k.center.getBlockZ());
                    if (WorldMap.base(c) != b) { c = b * WorldMap.PARTS; for (int q = c; q < (b + 1) * WorldMap.PARTS; q++) if (Math.hypot(map().centerX(q) - map().baseX(b), map().centerZ(q) - map().baseZ(b)) < Math.hypot(map().centerX(c) - map().baseX(b), map().centerZ(c) - map().baseZ(b))) c = q; }
                    k.capital = c;
                }
                all.put(key(k.name), k);
                for (UUID m : k.members) { byPlayer.put(m, k); }
                tags(k);
            }
            for (Map<?, ?> m : y.getMapList("wars")) {
                War w = new War();
                w.att = all.get(String.valueOf(m.get("att"))); w.def = all.get(String.valueOf(m.get("def")));
                if (w.att == null || w.def == null) continue;
                w.start = ((Number) m.get("start")).longValue(); w.end = ((Number) m.get("end")).longValue();
                w.killsA = ((Number) m.get("ka")).intValue(); w.killsD = ((Number) m.get("kd")).intValue();
                w.announced = w.active();
                wars.add(w);
            }
        }
        started = true;
        nextIncome = System.currentTimeMillis() + incomeMillis();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> { if (dirty) save(); }, 200L, 200L);
        plugin.getLogger().info("Kralliklar: " + all.size() + " krallik, " + wars.size() + " savas.");
    }

    private static List<Integer> widen(List<Integer> ids, int parts) {
        if (parts == WorldMap.PARTS) return ids;
        List<Integer> l = new ArrayList<>(); for (int b : ids) if (b >= 0) for (int q = 0; q < WorldMap.PARTS; q++) l.add(b * WorldMap.PARTS + q);
        return l;
    }

    private long incomeMillis() { return (long) (cfg("income-minutes", 30) * 60_000); }

    public void shutdown() {
        for (War w : wars) if (w.bar != null) w.bar.removeAll();
        if (started) save();
    }

    private void save() {
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        y.set("parts", WorldMap.PARTS);
        for (Kingdom k : all.values()) {
            String b = "kingdoms." + key(k.name) + ".";
            y.set(b + "name", k.name); y.set(b + "tag", k.tag); y.set(b + "paint", k.paint); y.set(b + "king", k.king.toString());
            y.set(b + "members", k.members.stream().map(UUID::toString).toList());
            y.set(b + "officers", k.officers.stream().map(UUID::toString).toList());
            y.set(b + "land", new ArrayList<>(k.land)); y.set(b + "marks", new ArrayList<>(k.marks)); y.set(b + "allies", new ArrayList<>(k.allies));
            y.set(b + "treasury", k.treasury); y.set(b + "capital", k.capital); y.set(b + "founded", k.founded); y.set(b + "shield", k.shieldUntil);
            if (k.center != null) Util.writeLoc(y, b + "center", k.center);
        }
        List<Map<String, Object>> ws = new ArrayList<>();
        for (War w : wars) ws.add(Map.of("att", key(w.att.name), "def", key(w.def.name), "start", w.start, "end", w.end, "ka", w.killsA, "kd", w.killsD));
        y.set("wars", ws);
        try { plugin.getDataFolder().mkdirs(); Util.save(y, file); } catch (IOException ex) { dirty = true; plugin.getLogger().severe("kingdoms.yml: " + ex.getMessage()); }
    }

    /** Harita ve kayit guncellensin. */
    private void changed() { dirty = true; plugin.mapViewer().dirty(); }

    private void tags(Kingdom k) { for (UUID m : k.members) chatTags.put(m, "§8[" + k.color().code() + k.tag + "§8] "); }

    void tell(Kingdom k, String msg) { for (UUID m : k.members) { Player p = plugin.in(InventoryManager.SMP, m); if (p != null) p.sendMessage(pre() + msg); } }

    private void announce(String msg) {
        for (Player p : Bukkit.getOnlinePlayers()) if (InventoryManager.SMP.equals(plugin.invs().mode(p))) p.sendMessage(pre() + msg);
        Bukkit.getConsoleSender().sendMessage(msg);
    }

    private boolean online(Kingdom k) { for (UUID m : k.members) if (plugin.in(InventoryManager.SMP, m) != null) return true; return false; }

    // ======================= bolge alma =======================
    /** Bolge neden alinamaz; alinabiliyorsa null. */
    public String claimError(Player p, int id) {
        Kingdom k = of(p.getUniqueId());
        if (id < 0) return "Dünya sınırının dışı.";
        if (k == null) return "Önce krallık kur: /krallik kur <isim> <etiket>";
        if (!k.leads(p.getUniqueId())) return "Bölgeyi sadece kral ve bakanlar alabilir.";
        if (owner[id] != null) return owner[id] == k ? "Burası zaten sizin." : "Bu bölge " + owner[id].name + " krallığının.";
        if (bossLand(id)) return "Burası boss toprağı, krallıklar alamaz. /bosslar";
        if (k.land.size() >= maxLand(k)) return "Bölge sınırına ulaştın (" + maxLand(k) + "). Üye sayısı arttıkça artar.";
        if (map().neighbours(id).stream().noneMatch(n -> owner[n] == k)) return "Sadece topraklarına komşu bölgeleri alabilirsin.";
        String h = homeError(k, id);
        if (h != null) return h;
        if (k.treasury < claimCost(k)) return "Hazinede " + PisanCore.fmt(claimCost(k)) + " Coin olmalı. /krallik yatir <miktar>";
        return null;
    }

    private String homeError(Kingdom k, int id) {
        for (var e : plugin.homes().all().entrySet()) {
            if (k != null && k.members.contains(e.getKey())) continue;
            for (Location l : e.getValue()) if (provinceAt(l) == id) return "Bu bölgede krallığından olmayan " + plugin.store().name(e.getKey()) + " oyuncusunun evi var.";
        }
        return null;
    }

    public boolean claim(Player p, int id) {
        String err = claimError(p, id);
        if (err != null) { p.sendMessage(pre() + "§c" + err); return false; }
        Kingdom k = of(p.getUniqueId());
        double cost = claimCost(k);
        k.treasury -= cost;
        k.land.add(id); owner[id] = k;
        for (Kingdom o : all.values()) o.marks.remove(id);
        changed();
        tell(k, "§a⚑ §f" + map().name(id) + " §abölgesi krallığa katıldı! §7(-" + PisanCore.fmt(cost) + ", toplam " + k.land.size() + "/" + maxLand(k) + ")");
        return true;
    }

    /** Haritadaki planlama isareti; kralligin tum uyeleri gorur. */
    public void toggleMark(Player p, int id) {
        Kingdom k = of(p.getUniqueId());
        if (id < 0) return;
        if (k == null || !k.leads(p.getUniqueId())) { p.sendMessage(pre() + "§cHedef işaretini sadece kral ve bakanlar koyabilir."); return; }
        if (!k.marks.remove(id)) {
            if (k.marks.size() >= 160) { p.sendMessage(pre() + "§cEn fazla 160 işaret koyabilirsin."); return; }
            k.marks.add(id);
        }
        changed();
    }

    // ======================= savas =======================
    public String warError(Player p, Kingdom e) {
        Kingdom k = of(p.getUniqueId());
        if (k == null) return "Bir krallığın yok.";
        if (!k.leads(p.getUniqueId())) return "Savaşı sadece kral ve bakanlar ilan edebilir.";
        if (e == null || e == k) return "Geçersiz hedef.";
        if (k.allies.contains(key(e.name))) return "Müttefikine savaş açamazsın. (/krallik ittifakboz " + e.name + ")";
        if (warOf(k) != null) return "Zaten bir savaştasın.";
        if (warOf(e) != null) return e.name + " şu an başka bir savaşta.";
        if (e.shieldUntil > System.currentTimeMillis()) return e.name + " koruma altında: " + Util.time((e.shieldUntil - System.currentTimeMillis()) / 1000);
        if (!online(e)) return e.name + " krallığından kimse çevrimiçi değil. Savaş için en az bir kişi oyunda olmalı.";
        if (k.treasury < cfg("war-cost", 2000)) return "Savaş için hazinede " + PisanCore.fmt(cfg("war-cost", 2000)) + " Coin olmalı.";
        return null;
    }

    public boolean declareWar(Player p, Kingdom e) {
        String err = warError(p, e);
        if (err != null) { p.sendMessage(pre() + "§c" + err); return false; }
        Kingdom k = of(p.getUniqueId());
        k.treasury -= cfg("war-cost", 2000);
        k.shieldUntil = 0; // saldiran kendi korumasini kaybeder
        War w = new War();
        w.att = k; w.def = e;
        w.start = System.currentTimeMillis() + (long) (cfg("war-prepare-minutes", 5) * 60_000);
        w.end = w.start + (long) (cfg("war-minutes", 45) * 60_000);
        wars.add(w);
        changed();
        announce("§4§l⚔ SAVAŞ İLANI! " + k.title() + " §7krallığı " + e.title() + " §7krallığına savaş açtı! §8(" + (int) cfg("war-prepare-minutes", 5) + " dk hazırlık)");
        for (Kingdom x : List.of(k, e)) for (UUID m : x.members) {
            Player o = plugin.in(InventoryManager.SMP, m);
            if (o == null) continue;
            o.sendTitle("§4§l⚔ SAVAŞ ⚔", k.title() + " §7→ " + e.title(), 10, 70, 20);
            o.playSound(o.getLocation(), Sound.EVENT_RAID_HORN, 1f, 1f);
        }
        return true;
    }

    private void endWar(War w, String msg, Kingdom loser) {
        if (w.bar != null) w.bar.removeAll();
        wars.remove(w);
        long shield = System.currentTimeMillis() + (long) (cfg("after-war-shield-hours", 24) * 3_600_000);
        if (loser != null) loser.shieldUntil = shield;
        else { w.att.shieldUntil = shield; w.def.shieldUntil = shield; }
        peace.remove(key(w.att.name)); peace.remove(key(w.def.name));
        announce("§6§l⚔ SAVAŞ BİTTİ! §7" + msg + " §8(Öldürme: " + w.att.name + " " + w.killsA + " - " + w.killsD + " " + w.def.name + ")");
        changed();
    }

    /** Savasta bolge ele gecirilebilir mi: kendi topragina komsu ya da dusman sinirinda olmali. */
    public boolean capturable(Kingdom att, Kingdom def, int id) {
        for (int n : map().neighbours(id)) if (owner[n] == att || owner[n] != def) return true;
        return map().neighbours(id).isEmpty();
    }

    private void capture(War w, int id, Kingdom att, Kingdom def) {
        w.progress.remove(id);
        def.land.remove(id); att.land.add(id); owner[id] = att;
        for (Kingdom o : all.values()) o.marks.remove(id);
        changed();
        announce("§c⚑ " + att.title() + " §7krallığı §f" + map().name(id) + " §7bölgesini " + def.title() + " §7krallığından aldı!");
        for (UUID m : att.members) { Player p = plugin.in(InventoryManager.SMP, m); if (p != null) p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f); }
        if (id != def.capital) return;
        double loot = Math.floor(def.land.isEmpty() ? def.treasury : def.treasury * cfg("capital-loot", 0.3));
        def.treasury -= loot; att.treasury += loot;
        if (def.land.isEmpty()) {
            endWar(w, def.title() + " §7krallığı yıkıldı! " + att.title() + " §7tüm topraklarını ve hazinesini aldı (" + coin(loot) + "§7).", def);
            remove(def);
        } else {
            def.capital = best(def);
            def.center = null;
            endWar(w, att.title() + " §7başkenti düşürdü ve " + coin(loot) + " §7yağmaladı! " + def.title() + " §7krallığının yeni başkenti: §f" + map().name(def.capital), def);
        }
    }

    /** Yeni baskent: en cok kendi komsusu olan bolge. */
    private int best(Kingdom k) {
        int b = -1; long bs = -1;
        for (int id : k.land) { long s = map().neighbours(id).stream().filter(n -> owner[n] == k).count(); if (s > bs) { bs = s; b = id; } }
        return b;
    }

    private void remove(Kingdom k) {
        War w = warOf(k);
        if (w != null) { if (w.bar != null) w.bar.removeAll(); wars.remove(w); }
        for (int id : k.land) owner[id] = null;
        for (UUID m : k.members) { byPlayer.remove(m); chatTags.remove(m); }
        String n = key(k.name);
        all.remove(n);
        for (Kingdom o : all.values()) o.allies.remove(n);
        invites.values().removeIf(n::equals);
        peace.remove(n); alliance.remove(n);
        changed();
        save();
    }

    // ======================= saniyelik dongu =======================
    private void tick() {
        long now = System.currentTimeMillis();
        for (War w : new ArrayList<>(wars)) tickWar(w, now);
        if (now >= nextIncome) {
            nextIncome = now + incomeMillis();
            for (Kingdom k : all.values()) if (online(k)) {
                double in = income(k);
                k.treasury += in; dirty = true;
                tell(k, "§eBölgelerinden vergi toplandı: §6+" + PisanCore.fmt(in) + " Coin §8(hazine: " + PisanCore.fmt(Math.floor(k.treasury)) + ")");
            }
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            int id = provinceAt(p.getLocation());
            Integer last = lastProvince.put(p.getUniqueId(), id);
            homeBonus(p, id);
            if (id < 0) continue;
            if (last == null || last != id) enter(p, last == null ? -1 : last, id);
            if (!noBorder.contains(p.getUniqueId())) border(p);
        }
        lastProvince.keySet().removeIf(u -> plugin.in(InventoryManager.SMP, u) == null);
    }

    private void enter(Player p, int from, int id) {
        Kingdom k = owner[id], old = from < 0 ? null : owner[from], mine = of(p.getUniqueId());
        if (from >= 0 && k == old) { p.sendActionBar("§7⚑ " + (k == null ? "§fSahipsiz" : k.title()) + " §8• §f" + map().name(id)); return; }
        if (bossLand(id)) return; // girisi BossLands yazar
        if (k == null) { p.sendActionBar("§7Sahipsiz topraklar §8• §f" + map().name(id)); return; }
        String rel = k == mine ? "§aKendi toprağın" : atWar(mine, k) ? raids(p, k) ? "§4§lDÜŞMAN TOPRAĞI §c(her şey serbest)" : "§4§lDÜŞMAN TOPRAĞI" : mine != null && mine.allies.contains(key(k.name)) ? "§bMüttefik toprağı" : "§7Yabancı toprak";
        p.sendTitle(k.title(), rel + " §8• §f" + map().name(id) + (id == k.capital ? " §6★ Başkent" : ""), 5, 30, 10);
    }

    /** Krallik sinirlarini oyuncunun cevresinde parcacikla cizer. */
    private void border(Player p) {
        Location l = p.getLocation();
        int px = l.getBlockX(), pz = l.getBlockZ(), r = 20, n = r * 2 + 2;
        // cevrede farkli bolge yoksa hic hesaplama
        int c = map().provinceAt(px, pz);
        boolean near = false;
        for (int[] d : new int[][]{{-r, -r}, {r, -r}, {-r, r}, {r, r}, {r, 0}, {-r, 0}, {0, r}, {0, -r}}) if (map().provinceAt(px + d[0], pz + d[1]) != c) near = true;
        if (!near) return;
        Kingdom[] o = new Kingdom[n * n];
        for (int z = 0; z < n; z++) for (int x = 0; x < n; x++) o[z * n + x] = ownerOf(map().provinceAt(px - r + x, pz - r + z));
        double y = l.getY() + 0.6;
        for (int z = 0; z < n - 1; z++) for (int x = 0; x < n - 1; x++) {
            Kingdom a = o[z * n + x], right = o[z * n + x + 1], down = o[(z + 1) * n + x];
            if (a != right) dust(p, a != null ? a : right, px - r + x + 1, y, pz - r + z + 0.5);
            if (a != down) dust(p, a != null ? a : down, px - r + x + 0.5, y, pz - r + z + 1);
        }
    }

    private void dust(Player p, Kingdom k, double x, double y, double z) {
        p.spawnParticle(Particle.DUST, x, y, z, 2, 0, 0.5, 0, 0, new Particle.DustOptions(Color.fromRGB(k.color().rgb()), 1.4f));
    }

    /**
     * Kendi topraginda krala fazladan can + hiz, bakana yalniz hiz. Topraktan cikinca can hemen, hiz birkac saniyede biter.
     * Can eki kalici yazilmaz (transient): oyuncu cikinca ya da sunucu cokunce ustunde kalmaz.
     */
    private void homeBonus(Player p, int province) {
        UUID id = p.getUniqueId();
        Kingdom k = ownerOf(province);
        boolean king = k != null && k.king.equals(id), lead = k != null && k.leads(id);
        var hp = p.getAttribute(Attribute.MAX_HEALTH);
        double add = king ? cfg("king-bonus-hearts", 2) * 2 : 0;
        if (hp != null) {
            AttributeModifier now = hp.getModifier(kingHeart);
            if (now != null && now.getAmount() != add) { hp.removeModifier(kingHeart); now = null; }
            if (now == null && add > 0) hp.addTransientModifier(new AttributeModifier(kingHeart, add, AttributeModifier.Operation.ADD_NUMBER, org.bukkit.inventory.EquipmentSlotGroup.ANY));
        }
        int speed = lead && !p.isDead() ? (int) cfg("leader-speed", 1) : 0;
        if (speed > 0) p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 80, speed - 1, true, false, true)); // iksirin daha guclu/uzun etkisini ezmez
    }

    private void tickWar(War w, long now) {
        if (!wars.contains(w)) return;
        if (w.bar == null) w.bar = Bukkit.createBossBar("", BarColor.RED, BarStyle.SOLID);
        Set<Player> show = new HashSet<>();
        for (Kingdom k : List.of(w.att, w.def)) for (UUID m : k.members) { Player p = plugin.in(InventoryManager.SMP, m); if (p != null && plugin.smp().isSmp(p.getWorld())) show.add(p); }
        for (Player p : w.bar.getPlayers()) if (!show.contains(p)) w.bar.removePlayer(p);
        for (Player p : show) w.bar.addPlayer(p);
        String vs = w.att.title() + " §c⚔ " + w.def.title();
        if (now < w.start) {
            long left = (w.start - now) / 1000;
            w.bar.setColor(BarColor.YELLOW);
            w.bar.setTitle(vs + " §7başlıyor: §e" + Util.time(left));
            w.bar.setProgress(clamp(left / Math.max(1, cfg("war-prepare-minutes", 5) * 60)));
            return;
        }
        if (!w.announced) { w.announced = true; announce("§4§l⚔ SAVAŞ BAŞLADI! " + vs + " §7Düşman bölgelerine girip dur, bölgeyi ele geçir! §cSavaş bitene kadar düşman toprağında kırmak, koymak ve sandık açmak serbest."); }
        if (now >= w.end) { endWar(w, "Süre doldu, " + vs + " §7savaşı ateşkesle bitti. Alınan bölgeler alanda kalır.", null); return; }
        w.bar.setColor(BarColor.RED);
        w.bar.setTitle(vs + " §7kalan: §f" + Util.time((w.end - now) / 1000) + " §8| §7" + w.killsA + " - " + w.killsD);
        w.bar.setProgress(clamp((w.end - now) / Math.max(1, cfg("war-minutes", 45) * 60_000)));

        Map<Integer, List<Player>> attack = new HashMap<>(), defend = new HashMap<>();
        for (Player p : show) {
            if (p.isDead() || (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE)) continue;
            int id = provinceAt(p.getLocation());
            Kingdom o = ownerOf(id), k = of(p.getUniqueId());
            if (o == null || (o != w.att && o != w.def)) continue;
            (o == k ? defend : attack).computeIfAbsent(id, x -> new ArrayList<>()).add(p);
        }
        double secs = Math.max(5, cfg("capture-seconds", 120) / WorldMap.PARTS); // ayni alani almak ayni sureyi ister
        w.progress.replaceAll((id, v) -> attack.containsKey(id) ? v : v - 1 / secs);
        w.progress.values().removeIf(v -> v <= 0);
        for (var e : attack.entrySet()) {
            int id = e.getKey();
            Kingdom def = owner[id], att = w.other(def);
            List<Player> as = e.getValue(), ds = defend.getOrDefault(id, List.of());
            String nm = "§f" + map().name(id) + (id == def.capital ? " §6★" : "");
            if (!capturable(att, def, id)) { for (Player p : as) p.sendActionBar("§c" + nm + " §7içeride kalıyor, önce sınırdaki bölgeleri al."); continue; }
            double cur = w.progress.getOrDefault(id, 0.0);
            int diff = as.size() - ds.size();
            if (diff > 0) cur += Math.min(3, diff) / secs / (id == def.capital ? 2 * WorldMap.PARTS : 1);
            else if (diff < 0) cur = Math.max(0, cur - 1 / secs);
            if (cur >= 1) { capture(w, id, att, def); if (!wars.contains(w)) return; continue; }
            boolean fresh = !w.progress.containsKey(id);
            w.progress.put(id, cur);
            if (fresh) tell(def, "§4⚠ " + att.title() + " §c" + nm + " §cbölgesine saldırıyor! §7(" + map().centerX(id) + ", " + map().centerZ(id) + ")");
            String bar = "§c⚔ " + nm + " §7ele geçiriliyor: §e%" + (int) (cur * 100) + (diff == 0 ? " §6(çekişmeli)" : diff < 0 ? " §c(savunma üstün)" : "");
            for (Player p : as) p.sendActionBar(bar);
            for (Player p : ds) p.sendActionBar(bar);
        }
    }

    private final Map<UUID, UUID> lastVictim = new HashMap<>();
    /** SMP'de oyuncu oldurme odulu: oyuncu / bakan / kral; iki krallik savastaysa katlanir. Araya baska oyuncu girmeden ayni oyuncu ikinci kez odul vermez. */
    private void killReward(Player a, Player v, Kingdom d, boolean war) {
        if (v.getUniqueId().equals(lastVictim.put(a.getUniqueId(), v.getUniqueId()))) { a.sendMessage(pre() + "§f" + v.getName() + " §7art arda öldürüldü, para ve XP verilmedi."); return; }
        int xp = (int) Math.min(cfg("kill-xp-max", 16000), v.calculateTotalExperiencePoints() * cfg("kill-xp-share", 0.5)); // olenin xp'si azalmaz; ust sinir birbirini oldurenler xp'yi sonsuza katlamasin diye
        if (xp > 0) { a.giveExp(xp); a.sendMessage(pre() + "§f" + v.getName() + " §7oyuncusunun XP'sinin yarısı kadar kazandın: §a+" + xp + " XP"); }
        UUID id = v.getUniqueId(); boolean king = d != null && d.king.equals(id), lead = d != null && d.leads(id);
        double c = king ? cfg("kill-coins-king", 500) : lead ? cfg("kill-coins-officer", 250) : cfg("kill-coins", 100);
        if (war) c *= cfg("kill-coins-war-multiplier", 2);
        if (c <= 0) return;
        plugin.store().deposit(a.getUniqueId(), InventoryManager.SMP, c);
        a.sendMessage(pre() + "§c⚔ §f" + v.getName() + (king ? " §6(Kral)" : lead ? " §b(Bakan)" : "") + " §7öldürüldü: §a+" + coin(c) + (war ? " §c(savaş x" + PisanCore.fmt(cfg("kill-coins-war-multiplier", 2)) + ")" : ""));
    }

    /** SMP'de olen XP'sini kaybetmez, yere de dusmez; yalniz canavar oldururse onda biri gider. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeathXp(PlayerDeathEvent e) {
        if (!plugin.smp().isSmp(e.getEntity().getWorld()) || !plugin.getConfig().getBoolean("kingdoms.keep-xp", true)) return;
        e.setKeepLevel(true); e.setDroppedExp(0);
        Player v = e.getEntity();
        if (v.getKiller() != null || !(e.getDamageSource().getCausingEntity() instanceof LivingEntity m) || m instanceof Player) return;
        int xp = v.calculateTotalExperiencePoints(), loss = (int) Math.round(xp * clamp(cfg("mob-death-xp-loss", 0.1)));
        if (loss <= 0) return;
        v.setExperienceLevelAndProgress(xp - loss);
        v.sendMessage(pre() + "§7Canavara yenildin, XP'nin %" + Math.round(cfg("mob-death-xp-loss", 0.1) * 100) + "'u gitti: §c-" + loss + " XP");
    }

    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity(), a = v.getKiller();
        if (a == null || a.equals(v) || !plugin.smp().isSmp(v.getWorld())) return;
        Kingdom k = of(a.getUniqueId()), d = of(v.getUniqueId());
        War w = atWar(k, d) ? warOf(k) : null;
        if (w != null && !w.active()) w = null;
        killReward(a, v, d, w != null);
        if (w == null) return;
        if (k == w.att) w.killsA++; else w.killsD++;
        double loot = Math.min(cfg("war-kill-loot", 250), Math.floor(d.treasury));
        d.treasury -= loot; k.treasury += loot; dirty = true;
        a.sendMessage(pre() + "§c⚔ Düşman askeri öldürüldü! §7Hazineye " + coin(loot));
    }

    // ======================= toprak korumasi =======================
    /** Oyuncu bu konumda insa edebilir / kirabilir mi. */
    public boolean canBuild(Player p, Location l) {
        if (p.getUniqueId().equals(ballUser)) return true;
        Kingdom k = ownerOf(provinceAt(l));
        return k == null || k.members.contains(p.getUniqueId()) || raids(p, k) || p.hasPermission("pisancore.admin");
    }

    /** Hazirlik bitip savas basladiysa iki krallik birbirinin topraginda sahipsiz arazideki gibi serbesttir (kirma, koyma, sandik, TNT). Botlar haric: yol acarken ev yikmasinlar. */
    private boolean raids(Player p, Kingdom o) {
        Kingdom k = of(p.getUniqueId()); War w = k == null ? null : warOf(k);
        return w != null && w.other(k) == o && w.active() && System.currentTimeMillis() < w.end && !bot(p);
    }
    private static boolean bot(Player p) {
        try { return p.getClass().getMethod("getHandle").invoke(p).getClass().getName().startsWith("com.pisan.bots."); } catch (ReflectiveOperationException ex) { return false; }
    }

    private boolean canUse(Player p, Location l) {
        if (canBuild(p, l)) return true;
        Kingdom mine = of(p.getUniqueId());
        return mine != null && mine.allies.contains(key(ownerOf(provinceAt(l)).name));
    }

    private void guard(Player p, Location l, Cancellable e) {
        if (canBuild(p, l)) return;
        e.setCancelled(true);
        warn(p, l);
    }

    private void warn(Player p, Location l) { p.sendActionBar("§cBurası " + ownerOf(provinceAt(l)).title() + " §ckrallığının toprağı."); }

    @EventHandler(ignoreCancelled = true) public void onBreak(BlockBreakEvent e) { guard(e.getPlayer(), e.getBlock().getLocation(), e); }
    @EventHandler(ignoreCancelled = true) public void onPlace(BlockPlaceEvent e) { guard(e.getPlayer(), e.getBlock().getLocation(), e); }
    @EventHandler(ignoreCancelled = true) public void onFill(PlayerBucketFillEvent e) { guard(e.getPlayer(), e.getBlock().getLocation(), e); }
    @EventHandler(ignoreCancelled = true) public void onEmpty(PlayerBucketEmptyEvent e) { guard(e.getPlayer(), e.getBlock().getLocation(), e); }

    private static final java.util.regex.Pattern ALTERS = java.util.regex.Pattern.compile(
            ".*(_AXE|_SHOVEL|_HOE|MINECART|_BOAT|_RAFT|_SPAWN_EGG)|FLINT_AND_STEEL|FIRE_CHARGE|BONE_MEAL|SHEARS|HONEYCOMB|END_CRYSTAL|ARMOR_STAND|ITEM_FRAME|GLOW_ITEM_FRAME|PAINTING|LEAD");

    @EventHandler
    @SuppressWarnings("deprecation")
    public void onInteract(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null || e.useInteractedBlock() == Event.Result.DENY) return;
        if (e.getAction() == Action.PHYSICAL) {
            if (b.getType() == Material.FARMLAND && !canBuild(e.getPlayer(), b.getLocation())) e.setCancelled(true);
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Location at = b.getLocation();
        if (canBuild(e.getPlayer(), at)) return;
        // arazi degistiren aletler (cakmak, kemik tozu, balta/kurek/capa, zirh askisi, vagon, tekne...)
        var it = e.getItem();
        if (it != null && ALTERS.matcher(it.getType().name()).matches() && !plugin.gear().mount(it)) e.setUseItemInHand(Event.Result.DENY);
        if (b.getState() instanceof Sign s && ChestShopManager.isShop(s) || b.getType() == Material.CRAFTING_TABLE || b.getType() == Material.ENDER_CHEST) return; // sandik dukkani tabelalari acik
        if (b.getType().isInteractable() && !canUse(e.getPlayer(), at)) { e.setUseInteractedBlock(Event.Result.DENY); warn(e.getPlayer(), at); }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityUse(PlayerInteractEntityEvent e) {
        Entity t = e.getRightClicked();
        if (t instanceof Player || t instanceof Monster || plugin.ghasts().is(t)) return; // hizli ghasta her yerde binilir (kimin binecegine GhastRide bakar)
        if (t instanceof Tameable pet && (e.getPlayer().getUniqueId().equals(pet.getOwnerUniqueId()) || t instanceof Wolf && !pet.isTamed())) return; // kendi hayvani ve yabani kurt
        if (!canUse(e.getPlayer(), t.getLocation())) { e.setCancelled(true); warn(e.getPlayer(), t.getLocation()); }
    }

    /** At tasima topu (PisanAtTopu) HIGHEST'te canBuild sorar: at her krallikta topa alinip birakilabilsin diye yalniz o tiklama boyunca izin verilir. */
    private UUID ballUser;
    private void ball(Player p, org.bukkit.inventory.EquipmentSlot hand) { ballUser = hand == org.bukkit.inventory.EquipmentSlot.HAND && PackManager.isBall(p.getInventory().getItemInMainHand()) ? p.getUniqueId() : null; }
    @EventHandler(priority = EventPriority.HIGH) public void onBall(PlayerInteractEvent e) { ball(e.getPlayer(), e.getHand()); }
    @EventHandler(priority = EventPriority.HIGH) public void onBall(PlayerInteractEntityEvent e) { ball(e.getPlayer(), e.getHand()); }
    @EventHandler(priority = EventPriority.MONITOR) public void onBallEnd(PlayerInteractEvent e) { ballUser = null; }
    @EventHandler(priority = EventPriority.MONITOR) public void onBallEnd(PlayerInteractEntityEvent e) { ballUser = null; }

    @EventHandler(ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) { guard(e.getPlayer(), e.getRightClicked().getLocation(), e); }

    private static Player source(Entity d) {
        if (d instanceof Player p) return p;
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return d instanceof TNTPrimed t && t.getSource() instanceof Player p ? p : null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onHanging(HangingBreakByEntityEvent e) { Player p = source(e.getRemover()); if (p != null) guard(p, e.getEntity().getLocation(), e); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Player a = source(e.getDamager());
        if (a == null) return;
        if (e.getEntity() instanceof Player v) {
            if (a.equals(v) || !plugin.smp().isSmp(v.getWorld())) return;
            Kingdom k = of(a.getUniqueId()), o = of(v.getUniqueId());
            if (k != null && o != null && (k == o || k.allies.contains(key(o.name)))) { e.setCancelled(true); a.sendActionBar("§cKrallık arkadaşına ve müttefikine vuramazsın."); }
            return;
        }
        if (e.getEntity() instanceof Enemy) return;
        guard(a, e.getEntity().getLocation(), e);
    }

    private void explode(List<Block> blocks, java.util.function.Predicate<Kingdom> may) { blocks.removeIf(b -> { Kingdom k = ownerOf(provinceAt(b.getLocation())); return k != null && !may.test(k); }); }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        Player by = source(e.getEntity());
        if (by != null) { explode(e.blockList(), k -> k.members.contains(by.getUniqueId()) || raids(by, k)); return; }
        if (!(e.getEntity() instanceof TNTPrimed || e.getEntity() instanceof org.bukkit.entity.minecart.ExplosiveMinecart || e.getEntity() instanceof EnderCrystal)) { explode(e.blockList(), k -> false); return; }
        // Redstone, firlatici, vagon: atesleyeni belli degil, yakildigi yere bakilir. Baris zamani yabanci bu topraga TNT koyamaz; disaridan atilansa ancak savasta, dusman yakindaysa kirar.
        Location from = e.getEntity().getOrigin() == null ? e.getLocation() : e.getEntity().getOrigin();
        Kingdom home = ownerOf(provinceAt(from));
        explode(e.blockList(), k -> k == home || fighting(k, home) || home == null && raiderNear(from, k));
    }
    private boolean fighting(Kingdom a, Kingdom b) { War w = a == null || b == null ? null : warOf(a); return w != null && w.other(a) == b && w.active() && System.currentTimeMillis() < w.end; }
    private boolean raiderNear(Location l, Kingdom k) { for (Player p : l.getWorld().getPlayers()) if (p.getLocation().distanceSquared(l) < 128 * 128 && raids(p, k)) return true; return false; }
    @EventHandler(ignoreCancelled = true) public void onExplode(BlockExplodeEvent e) { explode(e.blockList(), k -> false); }

    // Sinirin disindan piston ile toprak karistirma
    private boolean crosses(Block piston, List<Block> moved, org.bukkit.block.BlockFace dir) {
        if (provinceAt(piston.getLocation()) < 0) return false;
        Kingdom k = ownerOf(provinceAt(piston.getLocation()));
        for (Block b : moved) for (Block x : List.of(b, b.getRelative(dir))) { Kingdom o = ownerOf(provinceAt(x.getLocation())); if (o != null && o != k) return true; }
        return false;
    }
    @EventHandler(ignoreCancelled = true) public void onPiston(BlockPistonExtendEvent e) { if (crosses(e.getBlock(), e.getBlocks(), e.getDirection())) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onPiston(BlockPistonRetractEvent e) { if (crosses(e.getBlock(), e.getBlocks(), e.getDirection())) e.setCancelled(true); }

    /** Sinirin disindaki bir bloktan gelen etki (ates, firlatici) bu topraga gecebilir mi: yalniz ayni krallik ya da savas. */
    private boolean reaches(Location from, Location to) {
        Kingdom k = ownerOf(provinceAt(to)), home = ownerOf(provinceAt(from));
        return k == null || k == home || fighting(k, home) || home == null && raiderNear(from, k);
    }
    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (e.getPlayer() != null) guard(e.getPlayer(), e.getBlock().getLocation(), e);
        else if (e.getIgnitingBlock() != null && !reaches(e.getIgnitingBlock().getLocation(), e.getBlock().getLocation())) e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) { if (e.getIgnitingBlock() != null && !reaches(e.getIgnitingBlock().getLocation(), e.getBlock().getLocation())) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) {
        if (e.getBlock().getBlockData() instanceof org.bukkit.block.data.Directional d && !reaches(e.getBlock().getLocation(), e.getBlock().getRelative(d.getFacing()).getLocation())) e.setCancelled(true);
    }
    /** Wither, enderman, yikici; ve oyuncunun attigi seyin kirdigi bloklar (susu comlegi, sarkit). */
    @EventHandler(ignoreCancelled = true)
    public void onMobGrief(EntityChangeBlockEvent e) {
        Entity t = e.getEntity(); Location l = e.getBlock().getLocation();
        if (t instanceof Wither || t instanceof WitherSkull || t instanceof Enderman || t instanceof Ravager) { if (ownerOf(provinceAt(l)) != null) e.setCancelled(true); }
        else if (t instanceof Projectile && source(t) instanceof Player p) guard(p, l, e);
    }
    @EventHandler(ignoreCancelled = true)
    public void onSign(SignChangeEvent e) { guard(e.getPlayer(), e.getBlock().getLocation(), e); }
    /** Sandikli tekne ve vagon (bos tekne herkesindir, sahibi geri alabilsin). */
    @EventHandler(ignoreCancelled = true)
    public void onVehicle(org.bukkit.event.vehicle.VehicleDamageEvent e) { if (e.getVehicle() instanceof InventoryHolder && e.getAttacker() != null && source(e.getAttacker()) instanceof Player p) guard(p, e.getVehicle().getLocation(), e); }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        int a = provinceAt(e.getBlock().getLocation()), b = provinceAt(e.getToBlock().getLocation());
        if (a != b && ownerOf(b) != null && ownerOf(a) != ownerOf(b)) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { UUID id = e.getPlayer().getUniqueId(); invites.remove(id); confirm.remove(id); }

    // ======================= menu =======================
    private static final class Menu implements InventoryHolder { Inventory inv; @Override public Inventory getInventory() { return inv; } }

    private void open(Player p) {
        Kingdom k = of(p.getUniqueId());
        Menu h = new Menu();
        h.inv = Bukkit.createInventory(h, 27, PisanCore.color(k == null ? "&8Krallık" : "&8Krallık: " + k.name));
        h.inv.setItem(11, Util.icon(Material.FILLED_MAP, "&a&lDünya Haritası", "&7Tüm dünyayı ve krallıkları gör.", "&7Bölge al, hedef işaretle, savaş aç.", "", "&eKısayol: &fSHIFT + F", "&8ya da /harita"));
        if (k == null) {
            h.inv.setItem(13, Util.icon(Material.GOLDEN_HELMET, "&6&lKrallık Kur", "&7Ücret: &6" + PisanCore.fmt(cfg("create-cost", 5000)) + " Coin", "&7Bulunduğun bölge başkentin olur.", "", "&f/krallik kur <isim> <etiket>"));
            h.inv.setItem(15, Util.icon(Material.PAPER, "&b&lDavet", "&7Bir krallığa davet edildiysen:", "&f/krallik kabul"));
        } else {
            War w = warOf(k);
            h.inv.setItem(12, Util.icon(Material.GOLDEN_HELMET, k.title() + " &8[" + k.color().code() + k.tag + "&8]", "&7Kral: &f" + plugin.store().name(k.king), "&7Üye: &f" + k.members.size(),
                    "&7Bölge: &f" + k.land.size() + "/" + maxLand(k), "&7Başkent: &f" + (k.capital < 0 ? "-" : map().name(k.capital)),
                    k.shieldUntil > System.currentTimeMillis() ? "&aKoruma: " + Util.time((k.shieldUntil - System.currentTimeMillis()) / 1000) : "&7Koruma: &cyok", "", "&7Müttefik: &b" + (k.allies.isEmpty() ? "-" : String.join(", ", k.allies))));
            h.inv.setItem(13, Util.icon(Material.GOLD_BLOCK, "&6&lHazine: " + PisanCore.fmt(Math.floor(k.treasury)) + " Coin", "&7Gelir: &a+" + PisanCore.fmt(income(k)) + " &7/ " + (int) cfg("income-minutes", 30) + " dk",
                    "&7Sonraki bölge: &6" + PisanCore.fmt(claimCost(k)) + " Coin", "", "&eSol tık: &f1.000 yatır", "&eSağ tık: &f10.000 yatır", "&8/krallik yatir | cek <miktar>"));
            h.inv.setItem(14, Util.icon(Material.IRON_SWORD, "&c&lSavaş", w == null ? "&7Şu an barıştasın." : "&cDüşman: " + w.other(k).title(), "", "&f/krallik savas <krallık>", "&7Ücret: &6" + PisanCore.fmt(cfg("war-cost", 2000)) + " Coin"));
            h.inv.setItem(15, Util.icon(Material.ENDER_PEARL, "&d&lMerkeze Git", "&7Krallık merkezine ışınlan."));
        }
        h.inv.setItem(22, Util.icon(Material.BOOK, "&e&lNasıl oynanır?", "&71) Krallık kur, hazineye para yatır.", "&72) Haritadan komşu bölgeleri al.", "&73) Bölgeler düzenli vergi getirir.",
                "&74) Savaş aç, düşman bölgesinde", "&7   durarak toprağını ele geçir.", "&75) Başkenti düşen savaşı kaybeder."));
        p.openInventory(h.inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu) || !(e.getWhoClicked() instanceof Player p)) return;
        e.setCancelled(true);
        Kingdom k = of(p.getUniqueId());
        switch (e.getRawSlot()) {
            case 11 -> { p.closeInventory(); Bukkit.getScheduler().runTask(plugin, () -> plugin.mapViewer().open(p)); }
            case 13 -> { if (k != null) { deposit(p, k, e.isRightClick() ? 10000 : 1000); open(p); } }
            case 15 -> { if (k != null) { p.closeInventory(); goCenter(p, k); } }
            default -> { }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }

    private void deposit(Player p, Kingdom k, double amt) {
        if (!plugin.store().withdraw(p.getUniqueId(), InventoryManager.SMP, amt)) { p.sendMessage(pre() + "§cSMP cüzdanında bu kadar Coin yok."); return; }
        k.treasury += amt; dirty = true;
        tell(k, "§6" + p.getName() + " §ehazineye " + coin(amt) + " §eyatırdı. §8(toplam: " + PisanCore.fmt(Math.floor(k.treasury)) + ")");
    }

    /** Uyenin dogma yeri: merkezin cevresinde, kendi topraginda rastgele guvenli bir nokta. Merkez dustuyse baskent bolgesi; toprak yoksa null. */
    Location spawnSpot(UUID id) {
        Kingdom k = of(id);
        if (k == null || plugin.smp().world() == null) return null;
        World w = plugin.smp().world(); boolean set = centered(k);
        if (!set && (k.capital < 0 || owner[k.capital] != k)) return null;
        Location c = set ? k.center : new Location(w, map().centerX(k.capital), 0, map().centerZ(k.capital));
        double r = Math.max(2, cfg("respawn-radius", 25)); var rnd = java.util.concurrent.ThreadLocalRandom.current();
        for (int i = 0; i < 40; i++) {
            double a = rnd.nextDouble(Math.PI * 2), d = 2 + (r - 2) * Math.sqrt(rnd.nextDouble());
            Location l = RandomSpawn.safe(w, (int) Math.floor(c.getX() + Math.cos(a) * d), (int) Math.floor(c.getZ() + Math.sin(a) * d));
            if (l == null || ownerOf(provinceAt(l)) != k || set && Math.abs(l.getY() - c.getY()) > 12) continue; // cok yuksek kule, derin cukur olmasin
            l.setYaw(rnd.nextInt(360) - 180); return l;
        }
        return set ? k.center.clone() : null;
    }

    /** Dogma ekranindayken merkezin arazisi arkada yuklenir; yoksa dogma aninda sunucu takilirdi. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeathLoad(PlayerDeathEvent e) { if (plugin.smp().isSmp(e.getEntity().getWorld())) preload(of(e.getEntity().getUniqueId())); }

    private boolean centered(Kingdom k) { return k.center != null && plugin.smp().world().equals(k.center.getWorld()) && ownerOf(provinceAt(k.center)) == k; }
    void preload(UUID id) { preload(of(id)); }
    private void preload(Kingdom k) {
        World w = plugin.smp().world();
        if (k == null || w == null || !centered(k) && k.capital < 0) return;
        boolean set = centered(k); int x = (set ? k.center.getBlockX() : map().centerX(k.capital)) >> 4, z = (set ? k.center.getBlockZ() : map().centerZ(k.capital)) >> 4;
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) w.getChunkAtAsync(x + i, z + j).thenAccept(c -> { c.addPluginChunkTicket(plugin); Bukkit.getScheduler().runTaskLater(plugin, () -> c.removePluginChunkTicket(plugin), 400L); });
    }

    private void goCenter(Player p, Kingdom k) {
        if (!centered(k) && (k.capital < 0 || owner[k.capital] != k)) { p.sendMessage(pre() + "§cKrallığın toprağı yok."); return; }
        preload(k); // merkez savasta dustuyse baskent bolgesine gidilir
        plugin.homes().warmup(p, k.name + " merkezi", () -> centered(k) ? k.center : spawnSpot(p.getUniqueId()));
    }

    // ======================= komut =======================
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Sadece oyuncular."); return true; }
        if (!started) { p.sendMessage(pre() + "§cKrallıklar henüz yüklenmedi."); return true; }
        if (!InventoryManager.SMP.equals(plugin.invs().mode(p))) { p.sendMessage(pre() + "§cKrallıklar sadece SMP'de. §7(/smp)"); return true; }
        UUID me = p.getUniqueId();
        Kingdom k = of(me);
        String sub = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        String arg = a.length > 1 ? a[1] : null;
        switch (sub) {
            case "" -> open(p);
            case "kur" -> create(p, k, a);
            case "liste", "sira" -> {
                List<Kingdom> l = new ArrayList<>(all.values());
                l.sort((x, y) -> Integer.compare(y.land.size(), x.land.size()));
                p.sendMessage(PisanCore.color("&6&l⚑ Krallıklar &7(" + l.size() + ")"));
                int i = 1;
                for (Kingdom x : l) p.sendMessage(" §e" + i++ + ". " + x.title() + " §8[" + x.color().code() + x.tag + "§8] §7" + x.land.size() + " bölge, " + x.members.size() + " üye" + (warOf(x) != null ? " §c⚔" : ""));
            }
            case "bilgi" -> {
                Kingdom x = arg == null ? k : all.get(key(arg));
                if (x == null) { p.sendMessage(pre() + (arg == null ? "§cKrallığın yok." : "§cBöyle bir krallık yok.")); return true; }
                p.sendMessage(x.title() + " §8[" + x.color().code() + x.tag + "§8] §7- " + x.land.size() + "/" + maxLand(x) + " bölge");
                p.sendMessage(" §7Kral: §f" + plugin.store().name(x.king) + " §7Başkent: §f" + (x.capital < 0 ? "-" : map().name(x.capital)));
                StringBuilder sb = new StringBuilder();
                for (UUID m : x.members) sb.append(sb.isEmpty() ? "" : "§8, ").append(plugin.in(InventoryManager.SMP, m) != null ? "§a" : "§7").append(plugin.store().name(m));
                p.sendMessage(" §7Üyeler: " + sb);
                if (!x.allies.isEmpty()) p.sendMessage(" §7Müttefikler: §b" + String.join(", ", x.allies));
                if (x == k) p.sendMessage(" §7Hazine: " + coin(x.treasury) + " §7Gelir: §a+" + PisanCore.fmt(income(x)) + "/" + (int) cfg("income-minutes", 30) + "dk");
                if (x == k && k.leads(me)) p.sendMessage(" §7Kendi toprağında: " + (k.king.equals(me) ? "§c+" + PisanCore.fmt(cfg("king-bonus-hearts", 2)) + " kalp §7ve " : "") + "§bHız " + (int) cfg("leader-speed", 1));
            }
            case "kabul" -> {
                String n = invites.remove(me);
                Kingdom x = n == null ? null : all.get(n);
                if (x == null) { p.sendMessage(pre() + "§cBekleyen krallık davetin yok."); return true; }
                if (k != null) { p.sendMessage(pre() + "§cZaten bir krallıktasın."); return true; }
                if (x.members.size() >= cfg("max-members", 12)) { p.sendMessage(pre() + "§cKrallık dolu."); return true; }
                x.members.add(me); byPlayer.put(me, x); tags(x); dirty = true;
                tell(x, "§a" + p.getName() + " krallığa katıldı!");
            }
            case "red" -> { invites.remove(me); p.sendMessage(pre() + "§7Davet reddedildi."); }
            case "sinir" -> {
                boolean on = noBorder.remove(me);
                if (!on) noBorder.add(me);
                p.sendMessage(pre() + "§7Sınır çizgileri " + (on ? "§aaçık" : "§ckapalı") + "§7.");
            }
            default -> {
                if (k == null) { help(p, false); return true; }
                member(p, k, sub, arg, a);
            }
        }
        return true;
    }

    private void create(Player p, Kingdom mine, String[] a) {
        if (mine != null) { p.sendMessage(pre() + "§cZaten bir krallıktasın."); return; }
        if (a.length < 3) { p.sendMessage(pre() + "§cKullanım: §f/krallik kur <isim> <etiket>"); return; }
        String name = a[1], tag = a[2].toUpperCase(Locale.ROOT);
        if (!name.matches("[\\p{L}0-9_]{3,16}")) { p.sendMessage(pre() + "§cİsim 3-16 harf/rakam olmalı."); return; }
        if (!tag.matches("[A-Z0-9]{2,5}")) { p.sendMessage(pre() + "§cEtiket 2-5 harf/rakam olmalı (Türkçe karakter yok)."); return; }
        if (all.containsKey(key(name)) || all.values().stream().anyMatch(x -> x.tag.equals(tag))) { p.sendMessage(pre() + "§cBu isim ya da etiket alınmış."); return; }
        int id = provinceAt(p.getLocation());
        if (id < 0) { p.sendMessage(pre() + "§cKrallığı SMP ana dünyasında, başkent olacak bölgede kurmalısın."); return; }
        if (bossLand(id)) { p.sendMessage(pre() + "§cBoss toprağında krallık kurulamaz. §7Biraz uzaklaş."); return; }
        if (owner[id] != null) { p.sendMessage(pre() + "§cBu bölge " + owner[id].name + " krallığının."); return; }
        Kingdom k = new Kingdom();
        k.members.add(p.getUniqueId());
        String h = homeError(k, id);
        if (h != null) { p.sendMessage(pre() + "§c" + h); return; }
        double cost = cfg("create-cost", 5000);
        if (!plugin.store().withdraw(p.getUniqueId(), InventoryManager.SMP, cost)) { p.sendMessage(pre() + "§cKrallık kurmak " + coin(cost) + " §ctutar. §7(SMP cüzdanı)"); return; }
        k.name = name; k.tag = tag; k.king = p.getUniqueId();
        Set<Integer> used = new HashSet<>();
        for (Kingdom x : all.values()) used.add(x.paint);
        while (used.contains(k.paint) && k.paint < PAINTS.size() - 1) k.paint++;
        k.founded = System.currentTimeMillis();
        k.shieldUntil = k.founded + (long) (cfg("new-shield-hours", 48) * 3_600_000);
        k.capital = id; k.land.add(id); owner[id] = k; k.center = p.getLocation();
        for (int q = WorldMap.base(id) * WorldMap.PARTS, e = q + WorldMap.PARTS; q < e; q++) if (owner[q] == null && homeError(k, q) == null) { k.land.add(q); owner[q] = k; } // kurulus ucreti buyuk bolgenin tamamini kapsar
        all.put(key(name), k); byPlayer.put(p.getUniqueId(), k); tags(k);
        changed(); save();
        announce("§6§l⚑ " + k.title() + " §ekrallığı kuruldu! §7Kral: §f" + p.getName() + " §7Başkent: §f" + map().name(id));
        p.sendTitle(k.title(), "§eKrallığın kuruldu! §7Harita: §fSHIFT + F", 10, 80, 20);
    }

    private void member(Player p, Kingdom k, String sub, String arg, String[] a) {
        UUID me = p.getUniqueId();
        boolean king = k.king.equals(me), lead = k.leads(me);
        switch (sub) {
            case "s", "sohbet" -> { if (a.length > 1) tell(k, k.color().code() + "[" + k.tag + "] §f" + p.getName() + "§8: §f" + String.join(" ", Arrays.copyOfRange(a, 1, a.length))); }
            case "yatir" -> { Double d = amount(p, arg); if (d != null) deposit(p, k, d); }
            case "cek" -> {
                if (!king) { p.sendMessage(pre() + "§cHazineden sadece kral para çekebilir."); return; }
                Double d = amount(p, arg);
                if (d == null) return;
                if (warOf(k) != null) { p.sendMessage(pre() + "§cSavaş sırasında hazineden para çekilemez."); return; }
                if (k.treasury < d) { p.sendMessage(pre() + "§cHazinede bu kadar yok. §7(" + coin(k.treasury) + "§7)"); return; }
                k.treasury -= d; dirty = true;
                plugin.store().deposit(me, InventoryManager.SMP, d);
                tell(k, "§6" + p.getName() + " §ehazineden " + coin(d) + " §eçekti.");
            }
            case "al" -> claim(p, provinceAt(p.getLocation()));
            case "birak" -> {
                int id = provinceAt(p.getLocation());
                if (!lead) { p.sendMessage(pre() + "§cSadece kral ve bakanlar."); return; }
                if (ownerOf(id) != k) { p.sendMessage(pre() + "§cBu bölge sizin değil."); return; }
                if (id == k.capital) { p.sendMessage(pre() + "§cBaşkent bırakılamaz."); return; }
                if (warOf(k) != null) { p.sendMessage(pre() + "§cSavaş sırasında bölge bırakılamaz."); return; }
                k.land.remove(id); owner[id] = null; changed();
                tell(k, "§7" + map().name(id) + " bölgesi bırakıldı.");
            }
            case "baskent" -> {
                int id = provinceAt(p.getLocation());
                double cost = cfg("move-capital-cost", 10000);
                if (!king) { p.sendMessage(pre() + "§cSadece kral."); return; }
                if (ownerOf(id) != k || id == k.capital) { p.sendMessage(pre() + "§cBaşkent yapmak istediğin kendi bölgende durmalısın."); return; }
                if (warOf(k) != null) { p.sendMessage(pre() + "§cSavaş sırasında başkent taşınamaz."); return; }
                if (k.treasury < cost) { p.sendMessage(pre() + "§cBaşkenti taşımak için hazinede " + coin(cost) + " §colmalı."); return; }
                k.treasury -= cost; k.capital = id; changed();
                announce("§6★ " + k.title() + " §ekrallığının yeni başkenti: §f" + map().name(id));
            }
            case "merkez" -> goCenter(p, k);
            case "merkezayarla" -> {
                if (!lead) { p.sendMessage(pre() + "§cSadece kral ve bakanlar."); return; }
                if (ownerOf(provinceAt(p.getLocation())) != k) { p.sendMessage(pre() + "§cKendi toprağında olmalısın."); return; }
                k.center = p.getLocation(); dirty = true;
                p.sendMessage(pre() + "§aKrallık merkezi ayarlandı. §7(/krallik merkez)");
            }
            case "renk" -> {
                if (!king) { p.sendMessage(pre() + "§cSadece kral."); return; }
                for (int i = 0; i < PAINTS.size(); i++) if (PAINTS.get(i).name().equalsIgnoreCase(arg)) {
                    k.paint = i; tags(k); changed();
                    tell(k, "§eKrallık rengi değişti: " + k.title());
                    return;
                }
                StringBuilder sb = new StringBuilder();
                for (Paint c : PAINTS) sb.append(c.code()).append(c.name()).append(" ");
                p.sendMessage(pre() + "§7/krallik renk <renk>: " + sb);
            }
            case "davet" -> {
                if (!lead) { p.sendMessage(pre() + "§cSadece kral ve bakanlar davet edebilir."); return; }
                Player t = arg == null ? null : plugin.peer(p, arg);
                if (t == null) { p.sendMessage(pre() + "§cOyuncu çevrimiçi değil. §7/krallik davet <oyuncu>"); return; }
                if (byPlayer.containsKey(t.getUniqueId())) { p.sendMessage(pre() + "§cO zaten bir krallıkta."); return; }
                if (k.members.size() >= cfg("max-members", 12)) { p.sendMessage(pre() + "§cKrallık dolu."); return; }
                invites.put(t.getUniqueId(), key(k.name));
                p.sendMessage(pre() + "§a" + t.getName() + " davet edildi.");
                t.sendMessage(pre() + "§6" + p.getName() + " §eseni " + k.title() + " §ekrallığına davet etti. §a/krallik kabul §8(SMP'de) §7| §c/krallik red");
            }
            case "at" -> {
                UUID t = find(k, arg);
                if (!lead) { p.sendMessage(pre() + "§cSadece kral ve bakanlar."); return; }
                if (t == null || t.equals(me) || t.equals(k.king) || (!king && k.officers.contains(t))) { p.sendMessage(pre() + "§cBu oyuncuyu atamazsın."); return; }
                leave(k, t);
                tell(k, "§c" + plugin.store().name(t) + " krallıktan atıldı.");
                Player o = plugin.in(InventoryManager.SMP, t);
                if (o != null) o.sendMessage(pre() + "§c" + k.name + " krallığından atıldın.");
            }
            case "ayril" -> {
                if (king) { p.sendMessage(pre() + "§cKral ayrılamaz. §7/krallik kral <oyuncu> ya da /krallik sil"); return; }
                leave(k, me);
                tell(k, "§c" + p.getName() + " krallıktan ayrıldı.");
                p.sendMessage(pre() + "§7Krallıktan ayrıldın.");
            }
            case "bakan" -> {
                UUID t = find(k, arg);
                if (!king || t == null || t.equals(me)) { p.sendMessage(pre() + "§cKral, bir üyeyi bakan yapabilir: §7/krallik bakan <üye>"); return; }
                boolean now = k.officers.add(t);
                if (!now) k.officers.remove(t);
                dirty = true;
                tell(k, "§e" + plugin.store().name(t) + (now ? " artık bakan." : " artık bakan değil."));
            }
            case "kral" -> {
                UUID t = find(k, arg);
                if (!king || t == null || t.equals(me)) { p.sendMessage(pre() + "§cTahtı devretmek için: §7/krallik kral <üye>"); return; }
                k.king = t; k.officers.remove(t); k.officers.add(me); dirty = true;
                tell(k, "§6👑 Yeni kral: §f" + plugin.store().name(t));
            }
            case "sil" -> {
                if (!king) { p.sendMessage(pre() + "§cSadece kral."); return; }
                if (warOf(k) != null) { p.sendMessage(pre() + "§cSavaş sırasında krallık dağıtılamaz."); return; }
                Long t = confirm.get(me);
                if (t == null || t < System.currentTimeMillis()) {
                    confirm.put(me, System.currentTimeMillis() + 15000);
                    p.sendMessage(pre() + "§4Tüm topraklar silinecek! §cOnaylamak için 15 sn içinde tekrar §f/krallik sil §cyaz.");
                    return;
                }
                confirm.remove(me);
                plugin.store().deposit(me, InventoryManager.SMP, Math.floor(k.treasury));
                announce("§7" + k.title() + " §7krallığı dağıldı.");
                remove(k);
            }
            case "savas" -> {
                Kingdom e = arg == null ? null : all.get(key(arg));
                if (e == null) { p.sendMessage(pre() + "§cKullanım: §f/krallik savas <krallık> §7(/krallik liste)"); return; }
                declareWar(p, e);
            }
            case "teslim" -> {
                War w = warOf(k);
                if (!king || w == null) { p.sendMessage(pre() + (w == null ? "§cSavaşta değilsin." : "§cSadece kral.")); return; }
                Kingdom e = w.other(k);
                double pay = Math.floor(k.treasury * cfg("surrender-loot", 0.25));
                k.treasury -= pay; e.treasury += pay;
                endWar(w, k.title() + " §7teslim oldu ve " + e.title() + " §7krallığına " + coin(pay) + " §7ödedi.", k);
            }
            case "baris" -> {
                War w = warOf(k);
                if (!lead || w == null) { p.sendMessage(pre() + (w == null ? "§cSavaşta değilsin." : "§cSadece kral ve bakanlar.")); return; }
                Kingdom e = w.other(k);
                if (key(k.name).equals(peace.get(key(e.name)))) { endWar(w, w.att.title() + " §7ve " + w.def.title() + " §7barış imzaladı.", null); return; }
                peace.put(key(k.name), key(e.name));
                tell(k, "§aBarış teklifi gönderildi.");
                tell(e, k.title() + " §ebarış teklif ediyor. Kabul: §a/krallik baris");
            }
            case "ittifak" -> {
                Kingdom e = arg == null ? null : all.get(key(arg));
                if (!lead || e == null || e == k) { p.sendMessage(pre() + "§cKral/bakan: §f/krallik ittifak <krallık>"); return; }
                if (k.allies.contains(key(e.name))) { p.sendMessage(pre() + "§7Zaten müttefiksiniz."); return; }
                if (atWar(k, e)) { p.sendMessage(pre() + "§cSavaştayken ittifak kurulamaz."); return; }
                if (key(k.name).equals(alliance.get(key(e.name)))) {
                    alliance.remove(key(e.name));
                    k.allies.add(key(e.name)); e.allies.add(key(k.name)); changed();
                    announce("§b🤝 " + k.title() + " §7ve " + e.title() + " §7ittifak kurdu!");
                    return;
                }
                alliance.put(key(k.name), key(e.name));
                p.sendMessage(pre() + "§aİttifak teklifi gönderildi.");
                tell(e, k.title() + " §eittifak teklif ediyor. Kabul: §a/krallik ittifak " + k.name);
            }
            case "ittifakboz" -> {
                Kingdom e = arg == null ? null : all.get(key(arg));
                if (!lead || e == null || !k.allies.remove(key(e.name))) { p.sendMessage(pre() + "§cBöyle bir müttefikin yok."); return; }
                e.allies.remove(key(k.name)); changed();
                announce("§7" + k.title() + " §7ve " + e.title() + " §7ittifakı bozuldu.");
            }
            default -> help(p, true);
        }
    }

    private void leave(Kingdom k, UUID id) {
        k.members.remove(id); k.officers.remove(id); byPlayer.remove(id); chatTags.remove(id);
        dirty = true;
        plugin.mapViewer().dirty();
    }

    private UUID find(Kingdom k, String name) {
        if (name != null) for (UUID m : k.members) if (plugin.store().name(m).equalsIgnoreCase(name)) return m;
        return null;
    }

    private Double amount(Player p, String s) {
        try {
            double d = Math.floor(Double.parseDouble(s));
            if (d >= 1 && d <= 1e12) return d;
        } catch (RuntimeException ignored) { }
        p.sendMessage(pre() + "§cGeçerli bir miktar yaz.");
        return null;
    }

    private void help(Player p, boolean in) {
        p.sendMessage(PisanCore.color("&6&l⚑ Krallık komutları"));
        if (!in) { p.sendMessage(PisanCore.color(" &f/krallik kur <isim> <etiket> &8• &fkabul &8• &fred &8• &fliste &8• &fbilgi <krallık> &8• &f/harita")); return; }
        p.sendMessage(PisanCore.color(" &eToprak: &fal, birak, baskent, merkez, merkezayarla, renk, sinir &8• &f/harita (SHIFT+F)"));
        p.sendMessage(PisanCore.color(" &eHazine: &fyatir <miktar>, cek <miktar>"));
        p.sendMessage(PisanCore.color(" &eÜyeler: &fdavet, at, ayril, bakan, kral, sil, s <mesaj>"));
        p.sendMessage(PisanCore.color(" &eDiplomasi: &fsavas, baris, teslim, ittifak, ittifakboz, liste, bilgi"));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> out = new ArrayList<>();
        Kingdom k = s instanceof Player p ? of(p.getUniqueId()) : null;
        if (a.length == 1) out.addAll(k == null ? List.of("kur", "kabul", "red", "liste", "bilgi", "sinir")
                : List.of("al", "birak", "baskent", "merkez", "merkezayarla", "renk", "sinir", "yatir", "cek", "davet", "at", "ayril", "bakan", "kral", "sil", "s", "savas", "baris", "teslim", "ittifak", "ittifakboz", "liste", "bilgi"));
        else if (a.length == 2) switch (a[0].toLowerCase(Locale.ROOT)) {
            case "savas", "ittifak", "ittifakboz", "bilgi" -> { for (Kingdom x : all.values()) if (x != k) out.add(x.name); }
            case "davet" -> out.addAll(plugin.peerNames(s));
            case "at", "bakan", "kral" -> { if (k != null) for (UUID m : k.members) out.add(plugin.store().name(m)); }
            case "renk" -> { for (Paint c : PAINTS) out.add(c.name()); }
            default -> { }
        }
        String last = key(a[a.length - 1]);
        out.removeIf(x -> !key(x).startsWith(last));
        return out;
    }
}
