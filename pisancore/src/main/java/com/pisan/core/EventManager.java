package com.pisan.core;

import org.bukkit.*;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Sureli sunucu etkinlikleri (op):
 *  /event satis <carpan> <dk>     -> /sat ve market satislarinda ekstra para
 *  /event kazma <seviye> <dk>     -> herkese Haste (hizli kazma)
 *  /event anahtar <carpan> <dk>   -> anahtar dusme sansi carpani
 *  /event gorev <kaz|oldur|hasat> <adet> <dk>  -> tamamlayana ELINDEKI esya odul
 *  /event maden <hiz> <cevher> <sure>  -> blok kirma hizi + cevher dusurme carpani (sure: 30ay, 30gun, 60dk)
 *  /event durdur <tur|hepsi>     /event  -> aktif etkinlikler
 * Sona sky|smp eklenirse o modda, yazilmazsa komutu yazanin modunda baslar; diger mod gormez ve etkilenmez.
 * Bossbar + sohbet duyurulari; yeniden baslatmada devam eder (events.yml).
 */
public final class EventManager implements Listener, CommandExecutor, TabCompleter {

    enum Kind {
        SATIS("&6Satış Bonusu", BarColor.YELLOW), KAZMA("&bHızlı Kazma", BarColor.BLUE),
        ANAHTAR("&dAnahtar Şansı", BarColor.PINK), GOREV("&aGörev", BarColor.GREEN), HUNI("&eHızlı Huni", BarColor.YELLOW),
        MADEN("&bMaden Şenliği", BarColor.BLUE);
        final String title; final BarColor color;
        Kind(String t, BarColor c) { title = t; color = c; }
        static Kind of(String s) {
            return switch (s.toLowerCase(Locale.ROOT)) {
                case "satis", "satış", "sell" -> SATIS; case "kazma", "hiz", "haste" -> KAZMA;
                case "anahtar", "key" -> ANAHTAR; case "gorev", "görev", "quest" -> GOREV; case "huni", "hopper" -> HUNI;
                case "maden", "cevher", "kirma" -> MADEN; default -> null;
            };
        }
    }

    static final class Ev {
        final Kind kind; final String mode; final double value; final long start, end;
        double ore = 1; // MADEN: cevher carpani (value = kirma hizi)
        String task; int target; ItemStack reward;
        final Map<UUID, Integer> progress = new HashMap<>();
        final Set<UUID> done = new HashSet<>();
        transient BossBar bar; transient long lastAnnounceMin = -1;
        Ev(Kind k, String m, double v, long s, long e) { kind = k; mode = m; value = v; start = s; end = e; }
        /** Uzun sureli: bossbar/duyuru yok, giriste bilgi verilir. */
        boolean quiet() { return kind == Kind.HUNI || kind == Kind.MADEN && end - start > 86400000L; }
    }

    private static final Set<Material> MINE = EnumSet.noneOf(Material.class);
    private static final Set<Material> CROPS = Set.of(Material.WHEAT, Material.CARROTS, Material.POTATOES,
            Material.BEETROOTS, Material.NETHER_WART, Material.COCOA, Material.MELON, Material.PUMPKIN);
    static {
        for (Material m : Material.values()) {
            String n = m.name();
            if (!m.isLegacy() && (n.endsWith("_ORE") || n.equals("COBBLESTONE") || n.equals("STONE") || n.equals("BASALT")
                    || n.equals("ANCIENT_DEBRIS") || n.equals("DEEPSLATE") || n.equals("COBBLED_DEEPSLATE"))) MINE.add(m);
        }
    }

    private final PisanCore plugin;
    private final File file;
    private boolean loaded;
    private static final List<String> MODES = List.of(InventoryManager.SKY, InventoryManager.SMP);
    private final Map<String, EnumMap<Kind, Ev>> active = Map.of(InventoryManager.SKY, new EnumMap<>(Kind.class), InventoryManager.SMP, new EnumMap<>(Kind.class));
    private EnumMap<Kind, Ev> active(Player p) { return active.get(plugin.store().mode(p.getUniqueId())); }
    private List<Ev> all() { List<Ev> l = new ArrayList<>(); for (String m : MODES) l.addAll(active.get(m).values()); return l; }

    public EventManager(PisanCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "events.yml");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }

    // ======================= disari acik =======================
    public double keyMultiplier(String mode) { Ev e = active.get(mode).get(Kind.ANAHTAR); return e == null ? 1.0 : e.value; }
    public double sellMultiplier(String mode) { Ev e = active.get(mode).get(Kind.SATIS); return e == null ? 1.0 : e.value; }

    // ======================= yasam dongusu =======================
    public void start() {
        load();
        loaded = true;
        for (Ev h : all()) if (h.kind == Kind.HUNI) writeHopper(h.mode, hopperFor(h.value));
        hookShop();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void shutdown() {
        save();
        for (Ev e : all()) if (e.bar != null) e.bar.removeAll();
        for (Player p : Bukkit.getOnlinePlayers()) breakSpeed(p, 1);
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        load(y, InventoryManager.SKY); // eski bicim: mod ayrimi yokken
        for (String m : MODES) if (y.isConfigurationSection(m)) load(y.getConfigurationSection(m), m);
        if (!all().isEmpty()) plugin.getLogger().info(all().size() + " etkinlik devam ediyor.");
    }

    private void load(ConfigurationSection y, String mode) {
        for (String k : y.getKeys(false)) {
            Kind kind = Kind.of(k);
            ConfigurationSection s = y.getConfigurationSection(k);
            if (kind == null || s == null) continue;
            if (s.getLong("end") <= System.currentTimeMillis()) { if (kind == Kind.HUNI) writeHopper(mode, null); continue; }
            Ev e = new Ev(kind, mode, s.getDouble("value"), s.getLong("start"), s.getLong("end"));
            e.ore = s.getDouble("ore", 1);
            e.task = s.getString("task"); e.target = s.getInt("target"); e.reward = s.getItemStack("reward");
            ConfigurationSection pr = s.getConfigurationSection("progress");
            if (pr != null) for (String u : pr.getKeys(false)) e.progress.put(UUID.fromString(u), pr.getInt(u));
            for (String u : s.getStringList("done")) e.done.add(UUID.fromString(u));
            active.get(mode).put(kind, e);
        }
    }

    private void save() {
        if (!loaded) return; // yuklenmeden kapanirsa kayitli etkinlikleri bos listeyle ezme
        YamlConfiguration y = new YamlConfiguration();
        for (Ev e : all()) {
            String k = e.mode + "." + e.kind.name().toLowerCase(Locale.ROOT);
            y.set(k + ".value", e.value); y.set(k + ".start", e.start); y.set(k + ".end", e.end);
            if (e.kind == Kind.MADEN) y.set(k + ".ore", e.ore);
            if (e.kind == Kind.GOREV) {
                y.set(k + ".task", e.task); y.set(k + ".target", e.target); y.set(k + ".reward", e.reward);
                for (var p : e.progress.entrySet()) y.set(k + ".progress." + p.getKey(), p.getValue());
                List<String> d = new ArrayList<>(); for (UUID u : e.done) d.add(u.toString()); y.set(k + ".done", d);
            }
        }
        try { plugin.getDataFolder().mkdirs(); y.save(file); } catch (IOException ex) { plugin.getLogger().severe("events.yml: " + ex.getMessage()); }
    }

    // ======================= metinler =======================
    private static String num(double d) { return d == Math.floor(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.2f", d).replaceAll("0+$", ""); }

    private String describe(Ev e) {
        return switch (e.kind) {
            case SATIS -> "Satışlarda &f" + num(e.value) + "x &7para";
            case KAZMA -> "Herkese &fHaste " + CrateManager.roman((int) e.value) + " &7(hızlı kazma)";
            case ANAHTAR -> "Anahtar düşme şansı &f" + num(e.value) + " kat";
            case GOREV -> taskText(e) + " &7» Ödül: &f" + rewardName(e.reward);
            case HUNI -> "Huniler &f" + num(e.value) + "x &7hızlı eşya taşıyor";
            case MADEN -> "Kırma hızı &f" + num(e.value) + "x&7, cevher düşürme &f" + num(e.ore) + "x&7";
        };
    }

    private static String taskText(Ev e) {
        String what = switch (e.task) { case "oldur" -> "canavar öldür"; case "hasat" -> "olgun ekin hasat et"; default -> "taş/cevher kaz"; };
        return "&f" + e.target + " &7" + what;
    }

    private static String rewardName(ItemStack it) {
        if (it == null) return "?";
        var m = it.getItemMeta();
        String n = m != null && m.hasDisplayName() ? m.getDisplayName() : CrateManager.pretty(it.getType().name());
        return (it.getAmount() > 1 ? it.getAmount() + "x " : "") + n;
    }

    private static String left(long ms) {
        long s = Math.max(0, ms / 1000);
        if (s >= 60 * 86400) {
            LocalDate now = LocalDate.now();
            Period d = Period.between(now, now.plusDays(s / 86400));
            return d.toTotalMonths() + " ay" + (d.getDays() > 0 ? " " + d.getDays() + " gün" : "");
        }
        if (s >= 86400) return (s / 86400) + " gün " + ((s % 86400) / 3600) + " sa";
        if (s >= 3600) return (s / 3600) + " sa " + ((s % 3600) / 60) + " dk";
        return s >= 60 ? (s / 60) + " dk " + (s % 60) + " sn" : s + " sn";
    }

    private void broadcast(String mode, String msg) { plugin.broadcast(mode, pre() + PisanCore.color(msg)); }

    // ======================= tick =======================
    private void tick() {
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Ev e : all()) {
            if (now >= e.end) {
                if (e.bar != null) e.bar.removeAll();
                if (e.kind == Kind.HUNI) writeHopper(e.mode, null);
                broadcast(e.mode, "&7" + PisanCore.color(e.kind.title) + " &7etkinliği sona erdi."
                        + (e.kind == Kind.GOREV ? " &8(" + e.done.size() + " kişi tamamladı)" : ""));
                active.get(e.mode).remove(e.kind); changed = true;
                continue;
            }
            if (e.quiet()) continue;
            if (e.bar == null) e.bar = Bukkit.createBossBar("", e.kind.color, BarStyle.SEGMENTED_10);
            double frac = (double) (e.end - now) / Math.max(1, e.end - e.start);
            e.bar.setProgress(Math.max(0, Math.min(1, frac)));
            e.bar.setTitle(PisanCore.color(e.kind.title + " &8| &7" + describe(e) + " &8| &e" + left(e.end - now)));
            List<Player> in = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) if (e.mode.equals(plugin.separator().group(p))) in.add(p);
            for (Player p : e.bar.getPlayers()) if (!in.contains(p)) e.bar.removePlayer(p);
            for (Player p : in) if (!e.bar.getPlayers().contains(p)) e.bar.addPlayer(p);
            if (e.kind == Kind.KAZMA)
                for (Player p : in)
                    p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 60, Math.max(0, (int) e.value - 1), true, false, true));
            long minLeft = (e.end - now) / 60000;
            // tam dakika isaretinden hemen once (or. 9:59 kala) "Kalan 10 dk" de; 5 dakikada bir ve son 1 dakika
            if ((minLeft % 5 == 4 || minLeft == 0) && e.lastAnnounceMin != minLeft && (e.end - now) % 60000 > 58500 && now - e.start > 5000) {
                e.lastAnnounceMin = minLeft;
                broadcast(e.mode, e.kind.title + " &7» " + describe(e) + " &8| &eKalan: " + (minLeft + 1) + " dk");
            }
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            Ev e = miningEvent(p);
            breakSpeed(p, e == null ? 1 : e.value);
        }
        if (changed) save();
    }

    // ======================= maden (kirma hizi + cevher) =======================
    /** Oyuncunun su an bulundugu moddaki maden etkinligi; mod lobisinde null. */
    private Ev miningEvent(Player p) {
        EnumMap<Kind, Ev> m = active.get(plugin.separator().group(p));
        return m == null ? null : m.get(Kind.MADEN);
    }

    /**
     * Kirma hizi carpani (1 = normal). Hiz istemcide de hesaplandigi icin 1.20.5+ oyuncuya block_break_speed ozelligi,
     * bu ozelligi bilmeyen eski istemciye en yakin Acele (Haste) seviyesi verilir (seviye basina +%20).
     */
    private void breakSpeed(Player p, double mult) {
        AttributeInstance at = p.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (at == null) return;
        NamespacedKey key = new NamespacedKey(plugin, "event_break_speed");
        boolean legacy = mult != 1 && protocol(p) < 766;
        double want = legacy ? 0 : mult - 1;
        AttributeModifier cur = at.getModifier(key);
        if (cur == null ? want != 0 : cur.getAmount() != want) {
            if (cur != null) at.removeModifier(key);
            if (want != 0) at.addTransientModifier(new AttributeModifier(key, want, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
        int haste = legacy ? (int) Math.round((mult - 1) / 0.2) : 0;
        if (haste > 0) p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 60, haste - 1, true, false, true));
    }

    /** Oyuncunun gercek istemci protokolu (ViaVersion); ViaVersion yoksa guncel sayilir. */
    private static int protocol(Player p) {
        try {
            Plugin via = Bukkit.getPluginManager().getPlugin("ViaVersion");
            if (via == null) return Integer.MAX_VALUE;
            ClassLoader cl = via.getClass().getClassLoader();
            Object api = Class.forName("com.viaversion.viaversion.api.Via", true, cl).getMethod("getAPI").invoke(null);
            int v = (int) Class.forName("com.viaversion.viaversion.api.ViaAPI", true, cl).getMethod("getPlayerVersion", UUID.class).invoke(api, p.getUniqueId());
            return v <= 0 ? Integer.MAX_VALUE : v;
        } catch (Throwable t) { return Integer.MAX_VALUE; }
    }

    /**
     * Cevher carpani: 1.5x = her esya icin ortalama %50 fazla (kesirli kisim sansla). Skill cift dusurmesinden sonra calisir.
     * Blogun kendisi dusuyorsa (Ipeksi Dokunus, antik kalinti) bonus yok: koy-kir ile sonsuz cogaltilirdi.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOreDrop(BlockDropItemEvent e) {
        Material block = e.getBlockState().getType();
        if (!block.name().endsWith("_ORE")) return;
        Ev ev = miningEvent(e.getPlayer());
        if (ev == null || ev.ore <= 1) return;
        for (Item it : e.getItems()) {
            ItemStack st = it.getItemStack();
            if (st.getType() == block) continue;
            double extra = st.getAmount() * (ev.ore - 1);
            int add = (int) extra + (ThreadLocalRandom.current().nextDouble() < extra - (int) extra ? 1 : 0);
            if (add <= 0) continue;
            st.setAmount(Math.min(st.getMaxStackSize(), st.getAmount() + add));
            it.setItemStack(st);
        }
    }

    /** "30ay", "30gun", "12saat", "60dk"; birimsiz sayi gun sayilir. Bitis zamani (ms), gecersizse NumberFormatException. */
    private static long endOf(String s, long now) {
        String t = s.toLowerCase(Locale.ROOT).replace(',', '.'), n = t.replaceAll("[^0-9.]+$", ""), unit = t.substring(n.length());
        double v = Double.parseDouble(n);
        if (v <= 0) throw new NumberFormatException(s);
        return switch (unit) {
            case "ay" -> ZonedDateTime.now().plusMonths(Integer.parseInt(n)).toInstant().toEpochMilli();
            case "", "gun", "gün", "g" -> now + (long) (v * 86400000L);
            case "saat", "sa" -> now + (long) (v * 3600000L);
            case "dk" -> now + (long) (v * 60000L);
            default -> throw new NumberFormatException(s);
        };
    }

    // ======================= huni (spigot.yml) =======================
    /** kat -> {hopper-transfer, hopper-amount}. 16x = her tick 2 esya (normal: 8 tickte 1). */
    private static int[] hopperFor(double mult) {
        if (mult >= 16) return new int[]{1, 2};
        if (mult >= 8) return new int[]{1, 1};
        if (mult >= 4) return new int[]{2, 1};
        return new int[]{4, 1};
    }

    /** spigot.yml'de sadece o modun dunyalarina huni hizi yazar; c null ise ozel ayari kaldirir (genel ayara doner). */
    private boolean writeHopper(String mode, int[] c) {
        try {
            File f = new File(Bukkit.getWorldContainer(), "spigot.yml");
            YamlConfiguration y = new YamlConfiguration();
            y.load(f);
            for (World w : Bukkit.getWorlds()) {
                if (!mode.equals(plugin.invs().modeAt(w.getSpawnLocation())) || plugin.lobbyWorld(w)) continue;
                String k = "world-settings." + w.getName();
                y.set(k + ".ticks-per.hopper-transfer", c == null ? null : c[0]);
                y.set(k + ".hopper-amount", c == null ? null : c[1]);
                for (String s : List.of(k + ".ticks-per", k)) if (y.isConfigurationSection(s) && y.getConfigurationSection(s).getKeys(false).isEmpty()) y.set(s, null);
            }
            y.save(f);
            plugin.getLogger().info("Huni ayari (" + mode + "): " + (c == null ? "genel" : "hopper-transfer=" + c[0] + " hopper-amount=" + c[1]) + " (yeniden baslatinca gecerli)");
            return true;
        } catch (Exception ex) {
            plugin.getLogger().warning("spigot.yml yazilamadi: " + ex.getMessage());
            return false;
        }
    }

    /** Oyuncunun modundaki aktif etkinlikleri bildirir (giriste ve mod degisiminde). */
    void remind(Player p) {
        long now = System.currentTimeMillis();
        for (Ev ev : active(p).values())
            p.sendMessage(pre() + PisanCore.color(ev.kind.title + " &7etkinliği aktif! " + describe(ev) + " &8| &e" + left(ev.end - now)));
    }

    // ======================= etkiler =======================
    /** EconomyShopGUI satis sonrasi: ekstra para (yansima ile, derleme bagimliligi yok). */
    private void hookShop() {
        try {
            Plugin es = Bukkit.getPluginManager().getPlugin("EconomyShopGUI");
            if (es == null) return;
            @SuppressWarnings("unchecked")
            Class<? extends Event> cls = (Class<? extends Event>) Class.forName("me.gypopo.economyshopgui.api.events.PostTransactionEvent", true, es.getClass().getClassLoader());
            Method type = cls.getMethod("getTransactionType"), result = cls.getMethod("getTransactionResult"),
                    price = cls.getMethod("getPrice"), player = cls.getMethod("getPlayer");
            Bukkit.getPluginManager().registerEvent(cls, this, EventPriority.MONITOR, (l, ev) -> {
                if (!cls.isInstance(ev)) return;
                try {
                    Player p = (Player) player.invoke(ev);
                    double mult = p == null ? 1 : sellMultiplier(plugin.store().mode(p.getUniqueId()));
                    if (mult <= 1.0) return;
                    String t = type.invoke(ev).toString().toUpperCase(Locale.ROOT);
                    String r = result.invoke(ev).toString().toUpperCase(Locale.ROOT);
                    if (!t.contains("SELL") || !r.startsWith("SUCCESS")) return;
                    double bonus = Math.floor((double) price.invoke(ev) * (mult - 1) * 100) / 100.0;
                    if (bonus <= 0) return;
                    plugin.store().deposit(p.getUniqueId(), bonus);
                    p.sendMessage(pre() + "§6Etkinlik bonusu: §e+" + PisanCore.fmt(bonus) + " Coin §7(" + num(mult) + "x satış)");
                } catch (Throwable ignored) { }
            }, plugin);
            plugin.getLogger().info("Etkinlik: satis bonusu EconomyShopGUI'ye baglandi.");
        } catch (Throwable t) {
            plugin.getLogger().warning("Etkinlik: EconomyShopGUI satis olayina baglanilamadi: " + t);
        }
    }

    private void count(Player p, String task) {
        Ev e = active(p).get(Kind.GOREV);
        if (e == null || !task.equals(e.task) || e.done.contains(p.getUniqueId()) || p.getGameMode() != GameMode.SURVIVAL) return;
        int n = e.progress.merge(p.getUniqueId(), 1, Integer::sum);
        if (n >= e.target) {
            e.done.add(p.getUniqueId());
            e.progress.remove(p.getUniqueId());
            if (e.reward != null)
                for (ItemStack left : p.getInventory().addItem(e.reward.clone()).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
            p.sendTitle(PisanCore.color("&a&lGÖREV TAMAM!"), PisanCore.color("&7Ödül: &f" + rewardName(e.reward)), 5, 50, 10);
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            broadcast(e.mode, "&a" + p.getName() + " &7görevi tamamladı ve &f" + rewardName(e.reward) + " &7kazandı!");
            save();
        } else if (n % 10 == 0 || e.target - n <= 5) {
            p.sendActionBar(PisanCore.color("&aGörev: &f" + n + "&7/&f" + e.target + " &8(" + taskText(e) + "&8)"));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!active(e.getPlayer()).containsKey(Kind.GOREV)) return;
        Block b = e.getBlock(); Material t = b.getType();
        if (MINE.contains(t)) {
            if (!e.getPlayer().getInventory().getItemInMainHand().getType().name().endsWith("_PICKAXE")) return;
            if (plugin.skills().isPlaced(b)) return; // elle konan blok sayilmaz
            count(e.getPlayer(), "kaz");
        } else if (CROPS.contains(t)) {
            if (b.getBlockData() instanceof Ageable a && a.getAge() < a.getMaximumAge()) return;
            if ((t == Material.MELON || t == Material.PUMPKIN) && plugin.skills().isPlaced(b)) return;
            count(e.getPlayer(), "hasat");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof Enemy) || e.getEntity().getKiller() == null || !active(e.getEntity().getKiller()).containsKey(Kind.GOREV)) return;
        try { if (e.getEntity().getEntitySpawnReason() == org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.SPAWNER) return; }
        catch (Throwable ignored) { }
        count(e.getEntity().getKiller(), "oldur");
    }

    // ======================= komut =======================
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 0) { list(s); return true; }
        if (!s.hasPermission("pisancore.admin")) { list(s); return true; }
        // son arguman sky|smp ise hedef mod, yoksa komutu yazanin modu
        String mode = InventoryManager.parseMode(a[a.length - 1]);
        if (mode != null) a = Arrays.copyOf(a, a.length - 1);
        else if (s instanceof Player p) mode = plugin.store().mode(p.getUniqueId());
        if (mode == null || a.length == 0) { help(s); return true; }
        EnumMap<Kind, Ev> active = this.active.get(mode);
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("durdur") || sub.equals("stop") || sub.equals("bitir")) {
            String which = a.length > 1 ? a[1] : "hepsi";
            List<Kind> ks = which.equalsIgnoreCase("hepsi") ? new ArrayList<>(active.keySet()) : Optional.ofNullable(Kind.of(which)).map(List::of).orElse(List.of());
            if (ks.isEmpty()) { s.sendMessage(pre() + "§cDurdurulacak etkinlik yok."); return true; }
            for (Kind k : ks) { Ev e = active.remove(k); if (e != null && e.bar != null) e.bar.removeAll();
                if (k == Kind.HUNI && e != null) { writeHopper(mode, null); s.sendMessage(pre() + "§7Huni hızı sonraki yeniden başlatmada normale döner."); } if (e != null) broadcast(mode, "&7" + PisanCore.color(k.title) + " &7etkinliği durduruldu."); }
            save();
            return true;
        }
        Kind k = Kind.of(sub);
        if (k == null) { help(s); return true; }
        try {
            Ev e;
            long now = System.currentTimeMillis();
            if (k == Kind.HUNI) {
                if (a.length < 3) { help(s); return true; }
                double v = Double.parseDouble(a[1]), days = Double.parseDouble(a[2].replace(",", "."));
                if (v <= 1 || days <= 0) { help(s); return true; }
                int[] c = hopperFor(v);
                v = (8.0 / c[0]) * c[1];
                e = new Ev(k, mode, v, now, now + (long) (days * 86400000L));
                boolean ok = writeHopper(mode, c);
                s.sendMessage(pre() + (ok ? "§aspigot.yml güncellendi: hopper-transfer=" + c[0] + ", hopper-amount=" + c[1]
                        + ". §eSunucu yeniden başlayınca aktif olur." : "§cspigot.yml yazılamadı!"));
            } else if (k == Kind.MADEN) {
                if (a.length < 4) { help(s); return true; }
                double v = Double.parseDouble(a[1].replace(",", ".")), ore = Double.parseDouble(a[2].replace(",", "."));
                if (!(v >= 1 && v <= 5 && ore >= 1 && ore <= 10)) { help(s); return true; }
                e = new Ev(k, mode, v, now, endOf(a[3], now));
                e.ore = ore;
            } else if (k == Kind.GOREV) {
                if (a.length < 4) { help(s); return true; }
                String task = switch (a[1].toLowerCase(Locale.ROOT)) { case "kaz", "maden" -> "kaz"; case "oldur", "öldür", "kill" -> "oldur"; case "hasat", "tarim" -> "hasat"; default -> null; };
                int target = Integer.parseInt(a[2]); double min = Double.parseDouble(a[3]);
                if (task == null || target < 1 || min <= 0) { help(s); return true; }
                if (!(s instanceof Player p) || p.getInventory().getItemInMainHand().getType().isAir()) {
                    s.sendMessage(pre() + "§cÖdül olarak verilecek eşyayı eline al ve komutu oyunda yaz."); return true;
                }
                e = new Ev(k, mode, 0, now, now + (long) (min * 60000));
                e.task = task; e.target = target; e.reward = p.getInventory().getItemInMainHand().clone();
            } else {
                if (a.length < 3) { help(s); return true; }
                double v = Double.parseDouble(a[1].replace(",", ".")), min = Double.parseDouble(a[2].replace(",", "."));
                if (v <= 0 || min <= 0) { help(s); return true; }
                if (k == Kind.KAZMA) v = Math.max(1, Math.min(5, Math.round(v)));
                e = new Ev(k, mode, v, now, now + (long) (min * 60000));
            }
            Ev old = active.put(k, e);
            if (old != null && old.bar != null) old.bar.removeAll();
            save();
            plugin.broadcast(mode, "");
            broadcast(mode, "&6&l✦ ETKİNLİK BAŞLADI! ✦");
            broadcast(mode, e.kind.title + " &7» " + describe(e) + " &8| &e" + left(e.end - now));
            plugin.broadcast(mode, "");
            for (Player p : Bukkit.getOnlinePlayers()) if (mode.equals(plugin.separator().group(p))) {
                p.sendTitle(PisanCore.color(e.kind.title), PisanCore.color("&7" + describe(e)), 10, 60, 15);
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
            }
        } catch (NumberFormatException ex) { help(s); }
        return true;
    }

    private void list(CommandSender s) {
        List<Ev> active = s instanceof Player x ? new ArrayList<>(active(x).values()) : all();
        if (active.isEmpty()) { s.sendMessage(pre() + "§7Şu an aktif etkinlik yok."); return; }
        s.sendMessage(pre() + "§6Aktif etkinlikler:");
        long now = System.currentTimeMillis();
        for (Ev e : active) {
            String extra = "";
            if (e.kind == Kind.GOREV && s instanceof Player p)
                extra = e.done.contains(p.getUniqueId()) ? " &a(tamamladın)" : " &8(senin: " + e.progress.getOrDefault(p.getUniqueId(), 0) + "/" + e.target + ")";
            s.sendMessage(PisanCore.color(" " + (s instanceof Player ? "" : "[" + e.mode + "] ") + e.kind.title + " &7» " + describe(e) + " &8| &e" + left(e.end - now) + extra));
        }
    }

    private void help(CommandSender s) {
        s.sendMessage(pre() + "§6Etkinlik komutları:");
        s.sendMessage(" §e/event satis <çarpan> <dakika> §7- ör: /event satis 2 30");
        s.sendMessage(" §e/event kazma <seviye 1-5> <dakika> §7- herkese Haste");
        s.sendMessage(" §e/event anahtar <çarpan> <dakika> §7- ör: /event anahtar 3 15");
        s.sendMessage(" §e/event gorev <kaz|oldur|hasat> <adet> <dakika> §7- ödül: elindeki eşya");
        s.sendMessage(" §e/event huni <kat 2-16> <gün> §7- ör: /event huni 16 30 (yeniden başlatınca aktif)");
        s.sendMessage(" §e/event maden <kırma hızı 1-5> <cevher 1-10> <süre> §7- ör: /event maden 1.75 1.5 30gun §8(ay, gun, saat, dk)");
        s.sendMessage(" §e/event durdur <tür|hepsi> §7- etkinliği bitir");
        s.sendMessage(" §7Sona §fsky §7veya §fsmp §7ekle: hangi modda olacağı (yazmazsan bulunduğun mod)");
        s.sendMessage(" §e/event §7- aktif etkinlikler");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("pisancore.admin")) return List.of();
        List<String> out = new ArrayList<>();
        if (a.length == 1) out.addAll(List.of("satis", "kazma", "anahtar", "gorev", "huni", "maden", "durdur"));
        else if (a.length == 2 && a[0].equalsIgnoreCase("gorev")) out.addAll(List.of("kaz", "oldur", "hasat"));
        else if (a.length == 2 && a[0].equalsIgnoreCase("durdur")) out.addAll(List.of("hepsi", "satis", "kazma", "anahtar", "gorev", "huni", "maden"));
        else if (a.length == 2 && a[0].equalsIgnoreCase("huni")) out.addAll(List.of("2", "4", "8", "16"));
        else if (a[0].equalsIgnoreCase("maden") && a.length <= 4) out.addAll(a.length == 2 ? List.of("1.5", "1.75", "2") : a.length == 3 ? List.of("1.5", "2") : List.of("1ay", "30gun", "60dk"));
        else if (a.length == 2) out.addAll(List.of("2", "3"));
        else if (a.length == 3 && a[0].equalsIgnoreCase("gorev")) out.addAll(List.of("100", "500", "1000"));
        else if (a.length == 3 || a.length == 4 && a[0].equalsIgnoreCase("gorev")) out.addAll(List.of("15", "30", "60"));
        else out.addAll(MODES);
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.startsWith(last));
        return out;
    }
}
