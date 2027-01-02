package com.pisan.bots;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.pisan.core.PisanCore;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.HumanoidArm;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.*;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;

/**
 * Sabit 50 hesaptan, ayni anda en cok 10 tanesi oynayan sunucu oyunculari. Yalniz gercek bir oyuncu varken (ve son oyuncu ciktiktan 30 dakika sonrasina kadar)
 * oyundadirlar; gece 00:00'dan itibaren cikar, 01:00'de hepsi gitmis olur.
 */
public final class PisanBots extends JavaPlugin implements Listener {

    static final ZoneId TZ = ZoneId.of("Europe/Istanbul");

    Realm realm; final Shop shop = new Shop(); Talk talk;
    private final Map<UUID, Persona> personas = new LinkedHashMap<>();
    private final Map<UUID, Memory> memories = new HashMap<>();
    private final Map<UUID, Bot> online = new LinkedHashMap<>();
    private Map<String, String[]> skins = Map.of();
    /** SMP dogus noktasi (parca yuklemesin diye bir kez okunur). */
    Location spawn;
    private long lastReal, nextMove; private boolean debug;
    private final Random rnd = new Random();
    private long tickNanos, ticks, worst;

    @Override public void onEnable() {
        saveDefaultConfig();
        debug = getConfig().getBoolean("ayrinti", false);
        realm = new Realm(getPlugin(PisanCore.class)); talk = new Talk(this);
        try (BufferedReader r = read("botlar.txt")) { r.lines().filter(l -> !l.isBlank() && !l.startsWith("#")).forEach(l -> { Persona p = new Persona(l); personas.put(p.id, p); }); }
        catch (IOException | RuntimeException e) { getLogger().severe("botlar.txt okunamadi: " + e); }
        try (BufferedReader r = read("skinler.json")) { skins = new Gson().fromJson(r, new TypeToken<Map<String, String[]>>() { }.getType()); } catch (IOException e) { getLogger().warning("skinler: " + e); }
        for (Persona p : personas.values()) memories.put(p.id, new Memory(new File(getDataFolder(), "bots/" + p.name + ".yml")));
        shop.rate = m -> realm.core.modePrices().of("smp", m);
        shop.load(new File(getDataFolder().getParentFile(), "EconomyShopGUI/shops"));
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().runTaskTimer(this, this::tick, 1, 1);
        getServer().getScheduler().runTaskTimer(this, this::schedule, 100, 20);
        getServer().getScheduler().runTaskTimer(this, () -> { for (Bot b : online.values()) b.mem.save(); }, 6000, 6000);
        getLogger().info(personas.size() + " hesap, " + shop.size() + " dukkan fiyati, " + talk.size() + " cumle.");
    }
    @Override public void onDisable() { for (Bot b : new ArrayList<>(online.values())) leave(b); }

    BufferedReader read(String n) { return new BufferedReader(new InputStreamReader(Objects.requireNonNull(getResource(n)), StandardCharsets.UTF_8)); }
    boolean debugging() { return debug; }
    void debug(Bot b, String s) { if (debug) getLogger().info("<" + b.name() + "> " + s); }
    void later(int ticks, Runnable r) { if (isEnabled()) getServer().getScheduler().runTaskLater(this, r, Math.max(1, ticks)); }

    // ======================= erisim =======================
    Collection<Bot> bots() { return online.values(); }
    Persona persona(UUID u) { return u == null ? null : personas.get(u); }
    Bot bot(UUID u) { return online.get(u); }
    Memory memory(UUID u) { return memories.get(u); }
    Persona byName(String n) { for (Persona p : personas.values()) if (p.name.equalsIgnoreCase(n)) return p; return null; }
    int province(Bot b) { return realm.province(b.player().getLocation()); }
    boolean allBots(Realm.K k) { for (UUID u : k.members()) if (!personas.containsKey(u)) return false; return true; }
    boolean anyOnline(Realm.K k) { for (UUID u : k.members()) { Bot b = online.get(u); if (b != null && b.player().getWorld().getName().startsWith("pisan_smp")) return true; } return false; }
    static boolean real(Player p) { return !(((CraftPlayer) p).getHandle() instanceof Body); }

    /** Bu noktada bot yapisi var mi. */
    Memory worksAt(int x, int y, int z) {
        for (Memory m : memories.values()) for (Memory.Work w : m.works) if (x >= w.x() - 1 && z >= w.z() - 1 && x <= w.x() + w.w() && z <= w.z() + w.d() && y >= w.y() - 4) return m;
        return null;
    }
    boolean mine(BlockPos p, Memory m) { for (Memory.Work w : m.works) if (p.getX() >= w.x() - 1 && p.getZ() >= w.z() - 1 && p.getX() <= w.x() + w.w() && p.getZ() <= w.z() + w.d()) return true; return false; }
    boolean overlaps(int x, int z, int w, int d) {
        for (Memory m : memories.values()) for (Memory.Work k : m.works) if (x < k.x() + k.w() && k.x() < x + w && z < k.z() + k.d() && k.z() < z + d) return true;
        Location s = spawn; return Math.abs(x + w / 2.0 - s.getX()) < 70 && Math.abs(z + d / 2.0 - s.getZ()) < 70;
    }
    private final Map<Long, UUID> trees = new HashMap<>();
    /** Iki bot ayni agaca gitmesin. */
    boolean claimTree(Bot b, int x, int z) { UUID u = trees.get(BlockPos.asLong(x, 0, z)); return u == null || u.equals(b.who.id) || !online.containsKey(u); }

    /** Bolge ve ayni buyuk bolgedeki 3 kardesi bos mu (krallik dordunu birden alarak kurulur). */
    private boolean free(int id) { int q = com.pisan.core.WorldMap.base(id) * com.pisan.core.WorldMap.PARTS; for (int i = q; i < q + com.pisan.core.WorldMap.PARTS; i++) if (realm.owner(i) != null || realm.homes(i)) return false; return true; }

    int freeProvince(Bot b) {
        var map = realm.map(); int sp = realm.province(b.player().getLocation()); if (sp < 0) return -1;
        Map<Integer, Integer> hop = new HashMap<>(Map.of(sp, 0)); Deque<Integer> q = new ArrayDeque<>(List.of(sp)); int best = -1; double bs = 1e9;
        while (!q.isEmpty()) {
            int i = q.poll(), h = hop.get(i); if (h > 8) continue;
            for (int n : map.neighbours(i)) if (hop.putIfAbsent(n, h + 1) == null) q.add(n);
            if (!free(i) || map.terrain(i) == com.pisan.core.WorldMap.Terrain.DENIZ) continue;
            int near = 0; for (int n : map.neighbours(i)) if (realm.owner(n) != null) near++;
            double s = h * 0.75 + near * 2 + rnd.nextDouble() * 2; if (s < bs) { bs = s; best = i; }
        }
        return best;
    }
    /** Krallik kuracak bota bir kereligine kurulus parasi (ayar: kral-destek). */
    void support(Bot b) {
        double n = getConfig().getDouble("kral-destek", 0);
        if (n <= 0 || b.mem.stat("destek") > 0) return;
        b.mem.add("destek", (long) n); realm.core.store().deposit(b.who.id, "smp", n);
    }
    Bot friendOf(Bot b) {
        Bot best = null; double bs = -1e9; Realm.K k = realm.of(b.who.id);
        for (Bot o : online.values()) { if (o == b || !o.player().getWorld().equals(b.player().getWorld()) || o.dead()) continue; double s = b.mem.bond(o.name()) + (o.who.circle.equals(b.who.circle) ? 5 : 0) + (k != null && k.members().contains(o.who.id) ? 8 : 0) + rnd.nextInt(10); if (s > bs) { bs = s; best = o; } }
        return best;
    }

    // ======================= giris / cikis =======================
    Bot join(Persona p) {
        if (spawn == null) spawn = realm.core.smp().world().getSpawnLocation();
        if (online.containsKey(p.id) || Bukkit.getPlayerExact(p.name) != null) return null;
        String[] sk = skins.get(p.name);
        PropertyMap pm = sk == null ? PropertyMap.EMPTY : new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", sk[0], sk[1])));
        skin(p, sk);
        Body body = Body.join(new GameProfile(p.id, p.name, pm), (p.name.hashCode() & 7) == 0 ? HumanoidArm.LEFT : HumanoidArm.RIGHT, 18 + Math.floorMod(p.name.hashCode(), 60) + rnd.nextInt(15));
        Bot b = new Bot(this, p, memories.get(p.id), body);
        b.until = System.currentTimeMillis() + (30 + rnd.nextInt(80)) * 60_000L;
        online.put(p.id, b); b.start();
        return b;
    }
    void leave(Bot b) { if (online.remove(b.who.id) == null) return; try { b.close(); } finally { b.body.leave(); } }

    /** SkinsRestorer kuruluysa botun gorunumunu ona da bildirir ki girince ustune yazmasin. */
    private void skin(Persona p, String[] sk) {
        if (sk == null || getServer().getPluginManager().getPlugin("SkinsRestorer") == null) return;
        try { Skins.set(p.id, p.name, sk[0], sk[1]); } catch (Throwable t) { debugOnce(t); }
    }
    private boolean told; private void debugOnce(Throwable t) { if (!told) { told = true; getLogger().warning("SkinsRestorer: " + t); } }

    // ======================= her tik =======================
    private void tick() {
        long t = System.nanoTime();
        for (Bot b : new ArrayList<>(online.values())) {
            if (b.body.gone()) { online.remove(b.who.id); b.close(); continue; } // atildi
            try { b.tick(); } catch (RuntimeException e) { getLogger().log(java.util.logging.Level.WARNING, b.name() + " tik", e); }
            if (b.dead()) { getLogger().warning(b.name() + " cikariliyor (beyni durdu)"); leave(b); }
        }
        talk.tick();
        t = System.nanoTime() - t; tickNanos += t; ticks++; worst = Math.max(worst, t);
    }

    /** Su saatte kac bot oynasin. */
    /** Turkiye saati (deneme icin -Dpisanbots.kaydir=dakika ile kaydirilabilir). */
    static ZonedDateTime clock() { return ZonedDateTime.now(TZ).plusMinutes(Integer.getInteger("pisanbots.kaydir", 0)); }
    int target(ZonedDateTime now) {
        int max = Math.min(10, getConfig().getInt("en-fazla", 10)), h = now.getHour();
        if (h == 0) return Math.max(0, (int) Math.ceil(max * (1 - now.getMinute() / 52.0)) - (now.getMinute() > 4 ? 1 : 0));
        if (h < 7) return 0;
        double k = h < 10 ? 0.4 : h < 14 ? 0.65 : h < 18 ? 0.8 : 1;
        return Math.max(1, Math.min(max, (int) Math.round(max * k) + (now.getDayOfYear() * 7 + h * 3) % 3 - 1));
    }

    private void schedule() {
        long now = System.currentTimeMillis();
        boolean real = false; for (Player p : Bukkit.getOnlinePlayers()) if (real(p)) real = true;
        if (real && !wasReal && online.isEmpty()) nextMove = Math.max(nextMove, now + 15_000 + rnd.nextInt(55_000));
        wasReal = real;
        if (real) lastReal = now;
        boolean keep = now < openUntil; // yonetici: gercek oyuncu olmasa da su saate kadar oynasinlar
        ZonedDateTime z = clock();
        boolean open = getConfig().getBoolean("acik", true) && (real || keep || lastReal > 0 && now - lastReal < getConfig().getInt("bos-dakika", 30) * 60_000L);
        int want = open ? target(z) : 0;
        if (Bukkit.getTPS()[0] < 17 && now - started > 300_000) want = Math.min(want, Math.max(0, online.size() - 1)); // sunucu zorlaniyorsa azalirlar
        if (z.getHour() == 1 && !online.isEmpty() && !manual) { for (Bot b : new ArrayList<>(online.values())) leave(b); return; }
        if (now < nextMove || manual) return;
        Bot out = null; // suresi dolan
        for (Bot b : online.values()) if (now > b.until && calm(b)) { out = b; break; }
        if (out == null && online.size() > want) for (Bot b : online.values()) if (calm(b) && (out == null || b.until < out.until)) out = b;
        if (out != null) { Bot o = out; o.until = Long.MAX_VALUE; talk.leaving(o); later(60 + rnd.nextInt(100), () -> leave(o)); nextMove = now + (open ? 25_000 + rnd.nextInt(60_000) : 5_000 + rnd.nextInt(8_000)); return; }
        if (online.size() < want && (real || keep) && z.getHour() != 0) { Persona p = next(z.getHour()); if (p != null) join(p); nextMove = now + 25_000 + rnd.nextInt(online.size() < 3 ? 45_000 : 130_000); }
    }
    private long openUntil;
    private boolean manual, wasReal; private final long started = System.currentTimeMillis();
    private boolean calm(Bot b) { return b.foe == null && b.angry.isEmpty() && b.until != Long.MAX_VALUE && realm.war(realm.of(b.who.id)) == null || !getConfig().getBoolean("acik", true) || clock().getHour() == 0; }

    private Persona next(int hour) {
        double sum = 0; Map<Persona, Double> w = new LinkedHashMap<>(); long now = System.currentTimeMillis();
        for (Persona p : personas.values()) {
            if (online.containsKey(p.id) || Bukkit.getPlayerExact(p.name) != null) continue;
            Memory m = memories.get(p.id); if (now - m.lastSeen < 35 * 60_000L) continue;
            double x = p.awake(hour) ? 1 : 0.05; if (p.king()) x *= 2.2;
            for (Bot b : online.values()) if (b.who.circle.equals(p.circle)) x *= 1.9;
            Realm.K k = realm.of(p.id); if (k != null && realm.war(k) != null) x *= 5;
            w.put(p, x); sum += x;
        }
        double r = rnd.nextDouble() * sum; for (var e : w.entrySet()) if ((r -= e.getValue()) <= 0) return e.getKey();
        return null;
    }

    // ======================= olaylar =======================
    @EventHandler(priority = EventPriority.LOWEST)
    public void onLogin(AsyncPlayerPreLoginEvent e) { if (byName(e.getName()) != null) e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, "§cBu isim başkasına ait, lütfen başka bir isimle gir."); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) { Bot b = online.get(e.getPlayer().getUniqueId()); if (b != null && e.getState() == PlayerFishEvent.State.BITE) b.life.biting = true; }

    /** Sohbet SMP'de konusulur (modlar ayri); gercek oyuncunun yazdigini SMP'deki botlar gorur. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer(); if (personas.containsKey(p.getUniqueId())) return; String m = e.getMessage();
        later(1, () -> { if (p.isOnline() && p.getWorld().getName().startsWith("pisan_smp")) talk.heard(p, m, null); });
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTell(PlayerCommandPreprocessEvent e) {
        if (!real(e.getPlayer())) return; String[] a = e.getMessage().split(" ", 3); if (a.length < 3 || !Set.of("/msg", "/tell", "/w", "/m", "/minecraft:msg").contains(a[0].toLowerCase(Locale.ROOT))) return;
        Persona p = byName(a[1]); Bot b = p == null ? null : online.get(p.id); if (b != null) later(1, () -> talk.heard(e.getPlayer(), a[2], b));
    }
    /** Gercek oyuncu SMP'ye gecince. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer(); if (personas.containsKey(p.getUniqueId()) || !p.getWorld().getName().equals("pisan_smp") || e.getFrom().getName().startsWith("pisan_smp")) return;
        Long t = greeted.put(p.getUniqueId(), System.currentTimeMillis()); if (t == null || System.currentTimeMillis() - t > 900_000) later(80, () -> { if (p.isOnline()) talk.welcome(p); });
    }
    private final Map<UUID, Long> greeted = new HashMap<>();
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(org.bukkit.event.entity.PlayerDeathEvent e) { Player p = e.getEntity(); if (real(p) && p.getWorld().getName().startsWith("pisan_smp") && (p.getKiller() == null || real(p.getKiller()))) talk.about(p, "gercek.olum"); }
    @EventHandler(priority = EventPriority.MONITOR)
    public void onAdvance(org.bukkit.event.player.PlayerAdvancementDoneEvent e) { Player p = e.getPlayer(); var d = e.getAdvancement().getDisplay(); if (d != null && d.doesAnnounceToChat() && real(p) && p.getWorld().getName().startsWith("pisan_smp")) talk.about(p, "gercek.basarim"); }

    /** Ayrinti acikken: botun yapisinda kirdigi her blogu ve hangi adimin kirdigini yazar. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDig(org.bukkit.event.block.BlockBreakEvent e) {
        Bot b = debug ? online.get(e.getPlayer().getUniqueId()) : null; if (b == null) return;
        var k = e.getBlock(); if (!mine(new BlockPos(k.getX(), k.getY(), k.getZ()), b.mem)) return;
        debug(b, "yapida kirdi " + k.getType() + " " + k.getX() + "," + k.getY() + "," + k.getZ() + " [" + b.doing + "] " + b.life.digInfo(new BlockPos(k.getX(), k.getY(), k.getZ())) + " " + StackWalker.getInstance().walk(s -> s.map(f -> f.getFileName() + ":" + f.getLineNumber()).filter(f -> f.matches("(Nav|Life|Hands|Bot)\\.java.*")).distinct().limit(3).toList()));
    }

    private final Map<String, Integer> hits = new HashMap<>();
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        Bot b = online.get(e.getEntity().getUniqueId());
        Player a = e.getDamager() instanceof Player p ? p : e.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player p ? p : null;
        if (b == null || a == null || a.getUniqueId().equals(b.who.id) || e.getFinalDamage() <= 0) return;
        String k = a.getUniqueId() + ">" + b.who.id; int n = hits.merge(k, 1, Integer::sum); later(300, () -> hits.merge(k, -1, Integer::sum));
        b.mem.bond(a.getName(), -1);
        if (n >= 2) { b.angry.put(a.getUniqueId(), System.currentTimeMillis() + 20_000); UUID u = a.getUniqueId(); later(420, () -> b.angry.computeIfPresent(u, (x, t) -> t < System.currentTimeMillis() ? null : t)); if (n == 2) talk.moment(b, "vurdu:" + a.getName()); }
    }

    // ======================= yonetim (yalniz yetkili) =======================
    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        String k = a.length == 0 ? "durum" : a[0].toLowerCase(Locale.ROOT);
        Persona p = a.length > 1 ? byName(a[1]) : null; Bot b = p == null ? null : online.get(p.id);
        switch (k) {
            case "ac", "kapat" -> { getConfig().set("acik", k.equals("ac")); saveConfig(); openUntil = k.equals("ac") && a.length > 1 && a[1].matches("\\d{1,4}") ? System.currentTimeMillis() + Integer.parseInt(a[1]) * 60_000L : 0; s.sendMessage("Botlar " + (k.equals("ac") ? openUntil > 0 ? "açık, oyuncu olmasa da " + a[1] + " dakika oynayacaklar." : "açık." : "kapalı, sırayla çıkıyorlar.")); }
            case "gir" -> { manual = a.length > 2; if (p == null || join(p) == null) s.sendMessage("Olmadı (isim yanlış ya da zaten oyunda)."); }
            case "cik" -> { if (b != null) leave(b); else if (a.length > 1 && a[1].equals("hepsi")) for (Bot x : new ArrayList<>(online.values())) leave(x); }
            case "is" -> { if (b != null) { b.life.force = a.length > 2 ? a[2] : null; b.cut = true; } }
            case "ayrinti" -> { debug = !debug; s.sendMessage("ayrıntı: " + debug); }
            default -> {
                if (spawn == null) spawn = realm.core.smp().world().getSpawnLocation();
                s.sendMessage("SMP saati " + spawn.getWorld().getTime() + ". Oyunda " + online.size() + "/" + target(clock()) + ", " + (getConfig().getBoolean("acik", true) ? "açık" : "kapalı") + String.format(", tik ort %.2f ms en çok %.1f ms (yol %.2f ms)", tickNanos / 1e6 / Math.max(1, ticks), worst / 1e6, Nav.nanos / 1e6 / Math.max(1, ticks)));
                tickNanos = ticks = worst = 0; Nav.nanos = 0;
                for (Bot x : online.values()) s.sendMessage(" " + x.name() + " [" + x.doing + "] b" + province(x) + (realm.owner(province(x)) == null ? "" : ":" + realm.owner(province(x)).name()) + " " + x.body.getBlockX() + "," + x.body.getBlockY() + "," + x.body.getBlockZ() + " can=" + (int) x.body.getHealth() + " aclik=" + x.body.getFoodData().getFoodLevel() + " coin=" + (int) realm.coins(x.who.id) + (debug ? " hal=" + x.habits.log + " nav=" + x.nav.debug() + " " + inv(x) : ""));
            }
        }
        return true;
    }
    private String inv(Bot b) { Map<String, Integer> m = new TreeMap<>(); for (var i : b.player().getInventory().getContents()) if (i != null) m.merge(i.getType().name().toLowerCase(Locale.ROOT), i.getAmount(), Integer::sum); return m.toString(); }
    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> o = new ArrayList<>(); if (a.length == 1) o.addAll(List.of("durum", "ac", "kapat", "gir", "cik", "is")); else if (a.length == 2) for (Persona p : personas.values()) o.add(p.name);
        String q = a[a.length - 1].toLowerCase(Locale.ROOT); o.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(q)); return o;
    }
}
