package com.pisan.core;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.boss.BarColor;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;

import java.io.File;
import java.io.IOException;
import java.util.*;

import static org.bukkit.Material.*;

/**
 * Boss topraklari (/bosslar): SMP haritasinda taranmis 4 bolge. Her birinin kendi biyomu, arazisi, yaratiklari ve ortasinda element bossu vardir.
 * Bu sinif topraklari, korumayi, yaratiklari ve menuyu yonetir; dovus {@link LandBoss}, arazi {@link BossTerrain}.
 */
public final class BossLands implements Listener, CommandExecutor, TabCompleter {

    /** Yaratik: tabandaki canli, 3B modeli, can, hasar, olcek (canli / model). */
    record Beast(String rig, String name, EntityType base, double hp, double dmg, double size, double model, boolean fly) { }

    enum Element {
        ATES("ates", "Kor Diyarı", "Lav Muhafızı", "&6", 0xff5a14, BarColor.YELLOW, "boss_lav", EntityType.IRON_GOLEM, 1.75, 664, BASALT,
                new Material[]{POLISHED_BLACKSTONE_BRICKS, GILDED_BLACKSTONE, SHROOMLIGHT, POLISHED_BLACKSTONE, CRACKED_POLISHED_BLACKSTONE_BRICKS}, MAGMA_BLOCK, Sound.ENTITY_WARDEN_ROAR,
                new Beast("yar_akrep", "Köz Akrebi", EntityType.SPIDER, 34, 6, 1.0, 1.25, false), new Beast("yar_alev", "Alev Ruhu", EntityType.BLAZE, 26, 5, 1.0, 1.15, true)),
        BUZ("buz", "Ebedi Kış", "Buzul Kralı", "&b", 0x63d4ff, BarColor.BLUE, "boss_buz", EntityType.STRAY, 2.5, 695, PACKED_ICE,
                new Material[]{POLISHED_DIORITE, BLUE_ICE, SEA_LANTERN, PACKED_ICE, SNOW_BLOCK}, PACKED_ICE, Sound.ENTITY_ENDER_DRAGON_GROWL,
                new Beast("yar_kurt", "Buz Kurdu", EntityType.WOLF, 28, 6, 1.2, 1.2, false), new Beast("yar_yeti", "Kar Devi", EntityType.HUSK, 46, 8, 1.25, 1.35, false)),
        TOPRAK("toprak", "Kadim Orman", "Kadim Kök", "&a", 0x59b52f, BarColor.GREEN, "boss_kok", EntityType.ZOMBIE, 2.6, 1021, DIRT,
                new Material[]{MOSSY_STONE_BRICKS, MOSS_BLOCK, VERDANT_FROGLIGHT, MOSSY_COBBLESTONE, STONE_BRICKS}, MOSSY_COBBLESTONE, Sound.ENTITY_RAVAGER_ROAR,
                new Beast("yar_bocek", "Taş Böceği", EntityType.ENDERMITE, 40, 5, 2.6, 1.2, false), new Beast("yar_mantar", "Mantar Muhafız", EntityType.HUSK, 32, 7, 0.95, 1.1, false)),
        FIRTINA("firtina", "Fırtına Yaylası", "Fırtına Efendisi", "&d", 0x8f7bff, BarColor.PURPLE, "boss_firtina", EntityType.IRON_GOLEM, 1.7, 894, TUFF,
                new Material[]{DEEPSLATE_TILES, AMETHYST_BLOCK, PEARLESCENT_FROGLIGHT, DEEPSLATE_BRICKS, CRACKED_DEEPSLATE_TILES}, AMETHYST_BLOCK, Sound.ENTITY_LIGHTNING_BOLT_THUNDER,
                new Beast("yar_vatoz", "Gök Vatozu", EntityType.VEX, 22, 6, 1.6, 1.1, true), new Beast("yar_koc", "Şimşek Koçu", EntityType.RAVAGER, 42, 8, 0.62, 1.15, false));

        final String id, place, boss, color, rig; final int rgb, province; final BarColor bar; final EntityType base; final double size;
        final Material fill, debris; final Material[] floor; final Sound roar; final Beast[] beasts;
        Element(String id, String place, String boss, String color, int rgb, BarColor bar, String rig, EntityType base, double size, int province, Material fill, Material[] floor, Material debris, Sound roar, Beast... beasts) {
            this.id = id; this.place = place; this.boss = boss; this.color = color; this.rgb = rgb; this.bar = bar; this.rig = rig; this.base = base; this.size = size;
            this.province = province; this.fill = fill; this.floor = floor; this.debris = debris; this.roar = roar; this.beasts = beasts;
        }
        String title() { return PisanCore.color(color + "&l" + boss); }
        String land() { return PisanCore.color(color + "&l" + place); }
        static Element of(String s) { for (Element e : values()) if (e.id.equalsIgnoreCase(s)) return e; return null; }
    }

    static final class Land {
        final Element el; int province, x, y, z; boolean ready; long next; LandBoss boss; int wait;
        int x0, z0, x1, z1;
        Land(Element el) { this.el = el; }
        Location center(World w) { return new Location(w, x + .5, y + 1, z + .5); }
    }

    private static final class Mob3 { final LivingEntity e; final Beast b; final Land land; Rig rig; double walk; int hit = -99, born, level = 1; boolean called; Mob3(LivingEntity e, Beast b, Land l) { this.e = e; this.b = b; this.land = l; } }
    private static final class Menu implements InventoryHolder { Inventory inv; @Override public Inventory getInventory() { return inv; } }

    final PisanCore plugin;
    final NamespacedKey TAG;
    private final List<Land> lands = new ArrayList<>();
    private final Map<UUID, Mob3> mobs = new LinkedHashMap<>();
    private final Map<UUID, Land> inside = new HashMap<>();
    private final Random r = new Random();
    private World world;
    private int frame, second;

    public BossLands(PisanCore plugin) { this.plugin = plugin; TAG = new NamespacedKey(plugin, "boss_land"); installPack(); }

    String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    double cfg(String k, double d) { return plugin.getConfig().getDouble("boss-lands." + k, d); }
    World world() { return world; }
    private File file() { return new File(plugin.getDataFolder(), "bosslar.yml"); }

    /** Biyomlarin veri paketi ana dunyada yoksa koyar; biyomlar sunucunun bir sonraki acilisinda yuklenir. */
    private void installPack() {
        File dir = new File(Bukkit.getWorldContainer(), Bukkit.getWorlds().isEmpty() ? "world" : Bukkit.getWorlds().get(0).getName());
        File to = new File(dir, "datapacks/pisan_boss");
        try {
            for (String f : new String[]{"pack.mcmeta", "data/pisan/worldgen/biome/ates.json", "data/pisan/worldgen/biome/buz.json", "data/pisan/worldgen/biome/toprak.json", "data/pisan/worldgen/biome/firtina.json"}) {
                File x = new File(to, f);
                try (var in = plugin.getResource("boss-datapack/" + f)) {
                    byte[] b = in.readAllBytes();
                    if (x.exists() && Arrays.equals(b, java.nio.file.Files.readAllBytes(x.toPath()))) continue;
                    x.getParentFile().mkdirs(); java.nio.file.Files.write(x.toPath(), b);
                }
            }
        } catch (IOException ex) { plugin.getLogger().warning("Boss biyom paketi yazilamadi: " + ex.getMessage()); }
    }

    // ======================= kurulum =======================
    public void start() {
        world = plugin.smp().world();
        WorldMap m = plugin.worldMap();
        if (world == null || m == null) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file());
        for (Element el : Element.values()) {
            Land l = new Land(el);
            l.province = (int) cfg("provinces." + el.id, el.province);
            l.x = m.baseX(l.province); l.z = m.baseZ(l.province);
            l.x0 = l.x - 720; l.x1 = l.x + 720; l.z0 = l.z - 720; l.z1 = l.z + 720;
            l.ready = y.getBoolean(el.id + ".ready"); l.y = y.getInt(el.id + ".y", 70); l.next = y.getLong(el.id + ".next");
            m.rename(l.province, el.place);
            lands.add(l);
        }
        for (Entity e : world.getEntities()) if (e.getPersistentDataContainer().has(TAG)) e.remove();
        Bukkit.getScheduler().runTaskTimer(plugin, this::second, 40L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::animate, 40L, 2L);
        if (plugin.mapViewer() != null) plugin.mapViewer().dirty();
    }

    public void shutdown() {
        for (Land l : lands) if (l.boss != null) { l.boss.remove(); l.boss = null; }
        for (Mob3 m : new ArrayList<>(mobs.values())) drop(m, true);
    }

    void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Land l : lands) { y.set(l.el.id + ".ready", l.ready); y.set(l.el.id + ".y", l.y); y.set(l.el.id + ".next", l.next); }
        try { Util.save(y, file()); } catch (IOException ex) { plugin.getLogger().warning("bosslar.yml yazilamadi: " + ex.getMessage()); }
    }

    // ======================= sorgular =======================
    /** Harita / krallik icin: bolge boss topragiysa o toprak. */
    Land land(Element el) { for (Land l : lands) if (l.el == el) return l; return null; }
    Land byProvince(int id) { for (Land l : lands) if (l.province == WorldMap.base(id)) return l; return null; } // boss topragi: buyuk bolgenin 4 parcasi da
    Land at(World w, double x, double z) {
        if (w == null || !w.equals(world)) return null;
        for (Land l : lands) if (x >= l.x0 && x <= l.x1 && z >= l.z0 && z <= l.z1) return plugin.worldMap().baseAt((int) Math.floor(x), (int) Math.floor(z)) == l.province ? l : null;
        return null;
    }
    Land at(Location l) { return at(l.getWorld(), l.getX(), l.getZ()); }
    /** Botlar ve baska eklentiler de kullanir. */
    public boolean isLand(Location l) { return at(l) != null; }
    boolean arena(Location l) { Land x = at(l); return x != null && Math.hypot(l.getX() - x.x, l.getZ() - x.z) < 44; }

    String status(Land l) {
        if (!l.ready) return "§8Yakında";
        if (l.boss != null) return "§c⚔ Savaş sürüyor §7(" + (int) Math.ceil(100 * l.boss.hp / l.boss.max) + "%)";
        long left = l.next - System.currentTimeMillis();
        return left <= 0 ? "§a✔ Boss seni bekliyor" : "§7Boss §f" + Util.time(left / 1000) + " §7sonra doğacak";
    }

    static boolean fighter(Player p) { return !p.isDead() && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE); }
    List<Player> near(Location c, double rad) { List<Player> o = new ArrayList<>(); for (Player p : c.getWorld().getPlayers()) if (fighter(p) && p.getLocation().distanceSquared(c) < rad * rad) o.add(p); return o; }

    // ======================= her saniye =======================
    private void second() {
        second++;
        inside.keySet().removeIf(u -> Bukkit.getPlayer(u) == null);
        for (Player p : world.getPlayers()) {
            Land l = at(p.getLocation()), old = inside.get(p.getUniqueId());
            if (l == old) continue;
            if (l == null) { inside.remove(p.getUniqueId()); continue; }
            inside.put(p.getUniqueId(), l);
            p.sendTitle(l.el.land(), "§7" + l.el.boss + "'nın toprağı §8• " + status(l), 10, 50, 15);
            p.playSound(p.getLocation(), Sound.AMBIENT_CAVE, SoundCategory.AMBIENT, .8f, .7f);
        }
        for (Land l : lands) {
            if (!l.ready) continue;
            if (l.boss == null && l.next <= System.currentTimeMillis() && !near(l.center(world), 26).isEmpty() && world.isChunkLoaded(l.x >> 4, l.z >> 4) && l.center(world).getChunk().isEntitiesLoaded()) { if (++l.wait >= 3) spawn(l); } else l.wait = 0;
        }
        for (Mob3 m : new ArrayList<>(mobs.values())) {
            if (!m.e.isValid()) { drop(m, false); continue; }
            Player t = null; double best = Double.MAX_VALUE;
            for (Player p : world.getPlayers()) { double d = p.getLocation().distanceSquared(m.e.getLocation()); if (fighter(p) && d < best) { best = d; t = p; } }
            if (t == null || best > 72 * 72 || at(m.e.getLocation()) != m.land || m.e.getLocation().getY() < world.getMinHeight()) { drop(m, true); continue; }
            if (m.e instanceof Mob x) { Player want = best < 22 * 22 ? t : null; if (x.getTarget() != want) x.setTarget(want); if (x instanceof Wolf w) w.setAngry(want != null); if (x instanceof Vex v) v.setCharging(want != null && r.nextInt(3) == 0); }
        }
        if (second % 3 == 0) for (Player p : world.getPlayers()) {
            Land l = inside.get(p.getUniqueId());
            if (l == null || !l.ready || !fighter(p) || mobs.values().stream().filter(m -> m.land == l).count() >= cfg("creatures.max", 14)) continue;
            if (mobs.values().stream().filter(m -> m.e.getLocation().distanceSquared(p.getLocation()) < 40 * 40).count() >= cfg("creatures.per-player", 5)) continue;
            ambient(l, p);
        }
    }

    private static boolean free(Block b) { return b.isPassable() || b.getType() == SNOW; } // ince kar katmani
    private void ambient(Land l, Player p) {
        for (int t = 0; t < 6; t++) {
            double a = r.nextDouble() * Math.PI * 2, d = 15 + r.nextDouble() * 13; int x = (int) (p.getLocation().getX() + Math.cos(a) * d), z = (int) (p.getLocation().getZ() + Math.sin(a) * d);
            if (!world.isChunkLoaded(x >> 4, z >> 4) || at(world, x, z) != l || Math.hypot(x - l.x, z - l.z) < BossTerrain.ARENA + 8) continue;
            Block b = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING);
            while (b.getY() > p.getLocation().getBlockY() + 12) b = b.getRelative(0, -1, 0);
            for (int k = 0; k < 24 && !(b.getType().isSolid() && free(b.getRelative(0, 1, 0)) && free(b.getRelative(0, 2, 0))); k++) b = b.getRelative(0, -1, 0);
            if (!b.getType().isSolid() || Tag.LEAVES.isTagged(b.getType()) || b.getRelative(0, 1, 0).isLiquid() || Math.abs(b.getY() - p.getLocation().getY()) > 14) continue;
            creature(l, l.el.beasts[r.nextInt(l.el.beasts.length)], b.getLocation().add(.5, 1, .5), level(l, x, z), false); return;
        }
    }

    // ======================= yaratiklar =======================
    private static final String[] KEYS = {"tasci", "madenci", "demirci", "kasif", "sovalye"};
    private static final String[] RANK = {"&7", "&a", "&e", "&6", "&c"};

    /** Toprak kenarinda 1, arenanin dibinde 5: merkeze yaklastikca yaratiklar guclenir. */
    int level(Land l, double x, double z) {
        double in = Math.max(0, Math.hypot(x - l.x, z - l.z) - BossTerrain.ARENA), edge = plugin.worldMap().edge((int) Math.floor(x), (int) Math.floor(z)); // toprak yuvarlak degil: iki uzakligin orani
        return Math.max(1, Math.min(5, 1 + (int) (5 * edge / Math.max(1, edge + in))));
    }

    /** called: bossun cagirdigi yardimci (para ve anahtar vermez, dovus uzatilip kazanc saglanmasin). */
    void creature(Land l, Beast b, Location at, int level, boolean called) {
        double hp = b.hp * (1 + (level - 1) * cfg("creatures.hp-per-level", .45)), dmg = b.dmg * (1 + (level - 1) * cfg("creatures.damage-per-level", .25)); double big = 1 + (level - 1) * .07;
        LivingEntity e = (LivingEntity) world.spawn(at, b.base.getEntityClass(), x -> {
            LivingEntity le = (LivingEntity) x;
            le.getPersistentDataContainer().set(TAG, org.bukkit.persistence.PersistentDataType.STRING, l.el.id);
            le.setPersistent(false); le.setRemoveWhenFarAway(false); le.setCanPickupItems(false);
            le.setCustomName(PisanCore.color(RANK[level - 1] + "[Sv. " + level + "] " + l.el.color + b.name)); le.setCustomNameVisible(false);
            if (le instanceof Zombie z) z.setAdult();
            if (le instanceof Wolf w) w.setAdult();
            if (le.getEquipment() != null) le.getEquipment().clear();
            le.setSilent(b.base == EntityType.HUSK || b.base == EntityType.VEX);
            attr(le, org.bukkit.attribute.Attribute.MAX_HEALTH, hp); le.setHealth(hp);
            attr(le, org.bukkit.attribute.Attribute.ATTACK_DAMAGE, dmg); attr(le, org.bukkit.attribute.Attribute.SCALE, b.size * big); attr(le, org.bukkit.attribute.Attribute.FOLLOW_RANGE, 26);
            attr(le, org.bukkit.attribute.Attribute.ARMOR, 4); attr(le, org.bukkit.attribute.Attribute.STEP_HEIGHT, 1.1);
            if (b.base == EntityType.RAVAGER || b.base == EntityType.HUSK) attr(le, org.bukkit.attribute.Attribute.KNOCKBACK_RESISTANCE, .3);
        });
        Mob3 m = new Mob3(e, b, l); m.born = frame; m.level = level; m.called = called;
        mobs.put(e.getUniqueId(), m);
        rig(m);
        world.spawnParticle(Particle.POOF, at, 14, .5, .4, .5, .03);
    }

    static void attr(LivingEntity e, org.bukkit.attribute.Attribute a, double v) { var i = e.getAttribute(a); if (i != null) i.setBaseValue(v); }

    private void rig(Mob3 m) {
        if (!plugin.pack().enabled() || !PackManager.canVeil() || !Rig.exists(m.b.rig)) return;
        m.rig = new Rig(m.b.rig, m.e.getLocation(), (float) (m.b.model * (1 + (m.level - 1) * .07)), 2);
        m.rig.ride(m.e);
        plugin.pack().veil(m.e);
    }

    private void drop(Mob3 m, boolean kill) {
        mobs.remove(m.e.getUniqueId());
        if (m.rig != null) m.rig.remove();
        plugin.pack().forget(m.e);
        if (kill) m.e.remove();
    }
    int summoned(Land l) { int n = 0; for (Mob3 m : mobs.values()) if (m.land == l && Math.hypot(m.e.getX() - l.x, m.e.getZ() - l.z) < 32) n++; return n; }
    void clear(Land l) { for (Mob3 m : new ArrayList<>(mobs.values())) if (m.land == l && Math.hypot(m.e.getX() - l.x, m.e.getZ() - l.z) < 32) { world.spawnParticle(Particle.POOF, m.e.getLocation(), 12, .4, .4, .4, .03); drop(m, true); } }

    private void animate() {
        frame += 2;
        for (Land l : lands) if (l.boss != null && !l.boss.tick(frame)) l.boss = null;
        for (Mob3 m : mobs.values()) {
            Rig g = m.rig; LivingEntity e = m.e;
            if (g == null || !e.isValid()) continue;
            if (!g.valid()) { g.remove(); rig(m); continue; }
            if (!g.riding(e)) { g.ride(e); if (!g.riding(e)) continue; }
            g.lift = (float) (e.getY() - g.any().getY()) + (m.b.fly ? .15f + (float) Math.sin(frame * .1 + e.getEntityId()) * .12f : 0);
            g.yaw(e.getBodyYaw());
            boolean hurt = e.getNoDamageTicks() > e.getMaximumNoDamageTicks() - 6;
            g.tint(hurt ? Color.fromRGB(0xff5a5a) : Color.WHITE);
            double sp = Math.min(1, e.getVelocity().setY(0).length() * 12), t = frame + e.getEntityId() * 7; m.walk += .35 + sp * .5;
            double s = Math.sin(m.walk) * 32 * sp, br = Math.sin(t * .1) * 3; int k = frame - m.hit; double hit = k < 0 || k > 12 ? 0 : k < 4 ? k / 4.0 : 1 - (k - 4) / 8.0;
            boolean quad = m.b.rig.equals("yar_kurt") || m.b.rig.equals("yar_koc");
            g.pose(n -> switch (n) {
                case "govde" -> Rig.rot(m.b.fly ? br : br * .4, 0, Math.sin(m.walk) * 2 * sp, 0, Math.abs(Math.sin(m.walk)) * sp * .8, 0);
                case "kafa" -> Rig.rot(-hit * 28 + br, Math.sin(t * .05) * 9, 0, 0, 0, -hit * 2);
                case "kuyruk" -> m.b.rig.equals("yar_akrep") ? Rig.rot(-hit * 48 + br * 2, Math.sin(t * .08) * 8, 0) : m.b.rig.equals("yar_vatoz") ? Rig.rot(br * 3, Math.sin(t * .15) * 14, 0) : Rig.rot(8, Math.sin(t * .3) * 16, 0);
                case "halka" -> Rig.rot(0, t * 9 % 360, 0, 0, Math.sin(t * .12) * 2, 0);
                case "kanatsag" -> Rig.rot(0, 0, Math.sin(t * .22) * 24);
                case "kanatsol" -> Rig.rot(0, 0, -Math.sin(t * .22) * 24);
                case "kiskacsag" -> Rig.rot(0, -8 + hit * 26 + Math.sin(t * .13) * 6, 0);
                case "kiskacsol" -> Rig.rot(0, 8 - hit * 26 - Math.sin(t * .13) * 6, 0);
                case "ayaksag" -> Rig.rot(s * .5, 0, Math.cos(m.walk) * 8 * sp);
                case "ayaksol" -> Rig.rot(-s * .5, 0, Math.cos(m.walk) * 8 * sp);
                case "kolsag" -> Rig.rot(s + hit * 95, 0, 4 + br * .5);
                case "kolsol" -> Rig.rot(-s + (m.b.rig.equals("yar_yeti") ? hit * 95 : 0), 0, -4 - br * .5);
                case "bacaksag", "bacak1", "bacak4" -> Rig.rot(quad ? s : -s, 0, 0);
                case "bacaksol", "bacak2", "bacak3" -> Rig.rot(quad ? -s : s, 0, 0);
                default -> Rig.Pose.ZERO;
            }, 3);
        }
    }

    // ======================= boss =======================
    private void spawn(Land l) {
        if (l.boss != null) return;
        l.wait = 0;
        clear(l);
        l.boss = new LandBoss(this, l);
        plugin.broadcast(InventoryManager.SMP, pre() + "§c⚠ " + l.el.title() + " §e" + l.el.place + "§7'nda uyandı! §f/bosslar");
        if (plugin.mapViewer() != null) plugin.mapViewer().dirty();
    }

    /** Boss oldu: sure baslar, odul dagitilir. */
    void slain(Land l, Map<UUID, Double> damage) {
        l.next = System.currentTimeMillis() + (long) (cfg("respawn-minutes", 180) * 60_000);
        save(); clear(l);
        double total = damage.values().stream().mapToDouble(Double::doubleValue).sum(), min = cfg("rewards.min-percent", 2) / 100;
        List<Map.Entry<UUID, Double>> top = new ArrayList<>(damage.entrySet());
        top.removeIf(e -> total <= 0 || e.getValue() / total < min);
        top.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        if (top.isEmpty()) return;
        say("§a✔ " + l.el.title() + " §ayenildi! §7En çok hasar: §f" + String.join("§7, §f", top.stream().limit(3).map(e -> plugin.store().name(e.getKey()) + " §c%" + Math.round(100 * e.getValue() / total) + "§f").toList()));
        double pool = cfg("rewards.coins", 40000), sum = top.stream().mapToDouble(Map.Entry::getValue).sum();
        for (var e : top) {
            double c = Math.max(1, Math.round(pool * e.getValue() / sum)); // hasar payina gore
            plugin.store().deposit(e.getKey(), InventoryManager.SMP, c);
            Player p = plugin.in(InventoryManager.SMP, e.getKey());
            if (p != null) { p.sendMessage(pre() + "§aBoss payın: §6+" + PisanCore.fmt(c) + " Coin"); p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, .8f); }
        }
        if (plugin.clans() != null) plugin.clans().addPoints(InventoryManager.SMP, top.get(0).getKey(), plugin.getConfig().getLong("clans.points.boss", 30));
        // cekilis: hasar ne kadar coksa sans o kadar yuksek
        int draws = (int) cfg("rewards.key-draws", 3);
        for (int i = 1; i <= draws; i++) {
            int n = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                UUID id = pick(top); String key = r.nextDouble() * 100 < cfg("rewards.ejder-percent", 30) ? "ejder" : "usta";
                plugin.giveKey(id, InventoryManager.SMP, key, 1);
                say("§e🎲 " + n + ". anahtar çekilişi: §f" + plugin.store().name(id) + " " + (key.equals("ejder") ? "§c§lEjderha Anahtarı" : "§6§lUsta Anahtarı") + " §ekazandı!");
                Player p = plugin.in(InventoryManager.SMP, id);
                if (p != null) { p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, .7f, 1.3f); p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 40, .5, .8, .5, .3); }
            }, 50L + n * 35L);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            int one = Math.max(1, (int) cfg("rewards.pickaxe-one-in", 30));
            if (r.nextInt(one) != 0) { for (var e : top) { Player p = plugin.in(InventoryManager.SMP, e.getKey()); if (p != null) p.sendMessage(pre() + "§7Pisan Kazma bu sefer düşmedi. §8(" + one + "'da 1 şans)"); } return; }
            UUID id = pick(top); // cevrimdisiysa cevrimici birine
            for (int t = 0; t < 40 && plugin.in(InventoryManager.SMP, id) == null; t++) id = pick(top);
            Player p = plugin.in(InventoryManager.SMP, id);
            if (p == null) return;
            plugin.pickaxe().give(p);
            say("§d§l⛏ İNANILMAZ! §f" + p.getName() + " §dbosstan Pisan Kazma düşürdü!");
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }, 50L + (draws + 1) * 35L);
        if (plugin.mapViewer() != null) plugin.mapViewer().dirty();
    }

    private UUID pick(List<Map.Entry<UUID, Double>> top) {
        double x = r.nextDouble() * top.stream().mapToDouble(Map.Entry::getValue).sum();
        for (var e : top) if ((x -= e.getValue()) <= 0) return e.getKey();
        return top.get(0).getKey();
    }
    private void say(String s) { plugin.broadcast(InventoryManager.SMP, pre() + s); }

    // ======================= dovus olaylari =======================
    private static Player source(Entity d) { return d instanceof Player p ? p : d instanceof Projectile pr && pr.getShooter() instanceof Player p ? p : null; }
    boolean mine(Entity e) { return e.getPersistentDataContainer().has(TAG); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        Entity v = e.getEntity();
        for (Land l : lands) if (l.boss != null && v.equals(l.boss.body)) {
            Player p = e instanceof EntityDamageByEntityEvent x ? source(x.getDamager()) : null;
            if (p == null) { e.setCancelled(true); return; }
            double d = l.boss.hurt(p, e.getFinalDamage());
            if (d <= 0) e.setCancelled(true); else e.setDamage(0.001);
            return;
        }
        Mob3 m = mobs.get(v.getUniqueId());
        if (m != null) {
            Entity d = e instanceof EntityDamageByEntityEvent x ? x.getDamager() : null;
            boolean friend = d != null && (mine(d) || d instanceof Projectile pr && pr.getShooter() instanceof Entity s && mine(s));
            if (friend || d == null && e.getCause() != EntityDamageEvent.DamageCause.VOID && e.getCause() != EntityDamageEvent.DamageCause.KILL && e.getCause() != EntityDamageEvent.DamageCause.FIRE_TICK) e.setCancelled(true);
            return;
        }
        if (v instanceof Player p && e instanceof EntityDamageByEntityEvent x) {
            Mob3 a = mobs.get(x.getDamager().getUniqueId()); if (a != null) { a.hit = frame; special(a, p); }
            if (source(x.getDamager()) != null && source(x.getDamager()) != p && arena(p.getLocation())) { e.setCancelled(true); if (x.getDamager() instanceof Player o) o.sendActionBar("§cBoss arenasında oyuncular birbirine vuramaz."); }
        }
    }

    /** Yaratiklarin vurusunun elementi. */
    private void special(Mob3 m, Player p) {
        switch (m.b.rig) {
            case "yar_akrep", "yar_alev" -> p.setFireTicks(Math.max(p.getFireTicks(), 60));
            case "yar_kurt", "yar_yeti" -> { p.setFreezeTicks(Math.min(p.getMaxFreezeTicks() + 60, p.getFreezeTicks() + 90)); p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, 30, 0)); }
            case "yar_mantar" -> p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.POISON, 50, 0));
            case "yar_vatoz", "yar_koc" -> p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, p.getLocation().add(0, 1, 0), 18, .3, .6, .3, .1);
            default -> { }
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        Mob3 m = mobs.get(e.getEntity().getUniqueId());
        if (m == null) { if (mine(e.getEntity())) { e.getDrops().clear(); e.setDroppedExp(0); } return; }
        e.getDrops().clear(); e.setDroppedExp(m.called ? 0 : 4 + m.level * 2);
        Player p = e.getEntity().getKiller();
        if (p != null && !m.called && r.nextDouble() * 100 < cfg("creatures.key-chance", .8) * m.level * (plugin.ranks() == null ? 1 : plugin.ranks().keyMult(p.getUniqueId(), InventoryManager.SMP))) { // seviye arttikca hem sans hem anahtar iyilesir
            String found = KEYS[m.level - 1], key = plugin.generator().rankUp(p.getUniqueId(), InventoryManager.SMP, found);
            plugin.giveKey(p.getUniqueId(), InventoryManager.SMP, key, 1);
            p.sendMessage(pre() + e.getEntity().getCustomName() + " §eanahtar düşürdü: " + PisanCore.color(plugin.crates().keyName(plugin.crates().crate(key)) + (key.equals(found) ? "" : GeneratorListener.UP)));
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, .8f, 1.5f);
        }
        if (p != null && !m.called) { double c = Math.round(cfg("creatures.coins", 8) * m.level); plugin.store().deposit(p.getUniqueId(), InventoryManager.SMP, c); p.sendActionBar("§6+" + PisanCore.fmt(c) + " Coin §8• " + e.getEntity().getCustomName()); }
        world.spawnParticle(Particle.BLOCK, e.getEntity().getLocation().add(0, .7, 0), 40, .4, .5, .4, m.land.el.debris.createBlockData());
        drop(m, false);
    }

    /** Boss topraginda canavarlara olen esyalarini kaybetmez. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent e) {
        if (at(e.getEntity().getLocation()) == null || e.getEntity().getKiller() != null) return;
        e.setKeepInventory(true); e.getDrops().clear(); e.setKeepLevel(true); e.setDroppedExp(0);
        e.getEntity().sendMessage(pre() + "§7Boss toprağında öldün, eşyaların sende kaldı.");
    }

    @EventHandler(ignoreCancelled = true) public void onCombust(EntityCombustEvent e) { if (mine(e.getEntity()) && !(e instanceof EntityCombustByEntityEvent)) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onTransform(EntityTransformEvent e) { if (mine(e.getEntity())) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onMount(org.bukkit.event.entity.EntityMountEvent e) { if (mine(e.getMount()) && e.getEntity() instanceof LivingEntity) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onLead(PlayerInteractEntityEvent e) { if (mine(e.getRightClicked())) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        switch (e.getSpawnReason()) { case NATURAL, CHUNK_GEN, PATROL, REINFORCEMENTS, JOCKEY, VILLAGE_INVASION, SILVERFISH_BLOCK -> { if (at(e.getLocation()) != null) e.setCancelled(true); } default -> { } }
    }

    /** Arazi kurulmadan once dogmus koyun, tilki, zombi vb. (evcil ve adlandirilmis olanlar haric) topraktan kalkar. */
    @EventHandler
    public void onLoad(org.bukkit.event.world.EntitiesLoadEvent e) {
        if (!e.getWorld().equals(world)) return;
        for (Entity x : e.getEntities()) if (x instanceof Mob && !mine(x) && x.getCustomName() == null && !(x instanceof Tameable t && t.isTamed()) && !(x instanceof AbstractHorse) && at(x.getLocation()) != null) x.remove();
    }

    // ======================= koruma =======================
    private boolean locked(Block b, Player p) {
        if (at(b.getWorld(), b.getX(), b.getZ()) == null || p != null && p.hasPermission("pisancore.admin") && p.getGameMode() == GameMode.CREATIVE) return false;
        if (p != null) p.sendActionBar("§cBoss topraklarında blok kırılmaz ve konmaz.");
        return true;
    }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onBreak(BlockBreakEvent e) { if (locked(e.getBlock(), e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true) public void onPlace(BlockPlaceEvent e) { if (locked(e.getBlock(), e.getPlayer())) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onBucket(PlayerBucketEmptyEvent e) { if (locked(e.getBlock(), e.getPlayer())) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onFill(PlayerBucketFillEvent e) { if (locked(e.getBlock(), e.getPlayer())) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onHang(org.bukkit.event.hanging.HangingPlaceEvent e) { if (locked(e.getBlock(), e.getPlayer())) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true)
    public void onUse(PlayerInteractEvent e) { // agac soyma, yol acma, tohum, yatak...
        Block b = e.getClickedBlock();
        if (b == null || at(b.getWorld(), b.getX(), b.getZ()) == null) return;
        if (e.getAction() == Action.PHYSICAL) { if (b.getType() == TURTLE_EGG) e.setCancelled(true); return; }
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getItem() == null) return;
        String n = e.getItem().getType().name();
        if ((n.endsWith("_AXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE") || n.equals("BONE_MEAL") || n.equals("FLINT_AND_STEEL") || n.equals("FIRE_CHARGE") || n.equals("END_CRYSTAL") || n.endsWith("_MINECART") || n.equals("ARMOR_STAND")) && locked(b, e.getPlayer())) e.setUseItemInHand(Event.Result.DENY);
    }
    @EventHandler(ignoreCancelled = true) public void onExplode(EntityExplodeEvent e) { e.blockList().removeIf(b -> at(b.getWorld(), b.getX(), b.getZ()) != null); }
    @EventHandler(ignoreCancelled = true) public void onBoom(BlockExplodeEvent e) { e.blockList().removeIf(b -> at(b.getWorld(), b.getX(), b.getZ()) != null); }
    private void quiet(Block b, Cancellable e) { if (at(b.getWorld(), b.getX(), b.getZ()) != null) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true) public void onBurn(BlockBurnEvent e) { quiet(e.getBlock(), e); }
    @EventHandler(ignoreCancelled = true) public void onIgnite(BlockIgniteEvent e) { quiet(e.getBlock(), e); }
    @EventHandler(ignoreCancelled = true) public void onSpread(BlockSpreadEvent e) { quiet(e.getBlock(), e); }
    @EventHandler(ignoreCancelled = true) public void onFade(BlockFadeEvent e) { quiet(e.getBlock(), e); }
    @EventHandler(ignoreCancelled = true) public void onForm(BlockFormEvent e) { quiet(e.getBlock(), e); }
    @EventHandler(ignoreCancelled = true) public void onFlow(BlockFromToEvent e) { quiet(e.getBlock(), e); }
    @EventHandler(ignoreCancelled = true) public void onLeaf(LeavesDecayEvent e) { quiet(e.getBlock(), e); }
    @EventHandler(ignoreCancelled = true) public void onGrief(EntityChangeBlockEvent e) { quiet(e.getBlock(), e); }

    // ======================= menu / komut =======================
    /** Arenaya cikan yolun ucu. */
    private Location gate(Land l) {
        int y = l.y, good = l.z + BossTerrain.ARENA - 3, gy = y;
        for (int z = good; z <= l.z + 50; z++) { // arenadan disari yuru: hep arenaya kadar yurunebilen bir yer
            int f = Integer.MIN_VALUE;
            for (int d : new int[]{0, -1, 1}) { Block b = world.getBlockAt(l.x, y + d, z); if (b.getType().isSolid() && b.getType() != MAGMA_BLOCK && free(b.getRelative(0, 1, 0)) && free(b.getRelative(0, 2, 0))) { f = y + d; break; } }
            if (f == Integer.MIN_VALUE) break;
            y = f; good = z; gy = y;
        }
        return new Location(world, l.x + .5, gy + 1, good + .5, 180, 0);
    }

    private void open(Player p) {
        Menu h = new Menu();
        h.inv = Bukkit.createInventory(h, 27, PisanCore.color("&4Boss Toprakları"));
        int[] slots = {10, 12, 14, 16}; Material[] flat = {MAGMA_BLOCK, BLUE_ICE, MOSS_BLOCK, AMETHYST_BLOCK};
        for (int i = 0; i < lands.size(); i++) {
            Land l = lands.get(i);
            h.inv.setItem(slots[i], plugin.pack().icon(p, Util.icon(flat[i], l.el.color + "&l" + l.el.boss, "&7" + l.el.place + " &8(" + l.x + ", " + l.z + ")", "", status(l), "",
                    "&7Ödül: &6" + PisanCore.fmt(cfg("rewards.coins", 40000)) + " Coin &7(hasara göre bölünür)", "&7" + (int) cfg("rewards.key-draws", 3) + " çekiliş: &6Usta &7ya da &cEjderha Anahtarı", "&71/" + (int) cfg("rewards.pickaxe-one-in", 30) + " ihtimalle &dPisan Kazma", "",
                    l.ready ? "&eTıkla ve ışınlan" : "&8Henüz açılmadı"), "ikon_element_" + l.el.id));
        }
        p.openInventory(h.inv);
    }

    private void go(Player p, Land l) {
        if (!l.ready) { p.sendMessage(pre() + "§cBu toprak henüz açılmadı."); return; }
        plugin.homes().warmup(p, l.el.place, () -> gate(l));
    }

    @EventHandler
    public void onMenu(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu)) return;
        e.setCancelled(true);
        int i = (e.getRawSlot() - 10) / 2;
        if (e.getRawSlot() < 10 || e.getRawSlot() > 16 || e.getRawSlot() % 2 != 0 || i >= lands.size() || !(e.getWhoClicked() instanceof Player p)) return;
        p.closeInventory(); go(p, lands.get(i));
    }
    @EventHandler public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (world == null) { s.sendMessage(pre() + "§cSMP dünyası hazır değil."); return true; }
        Element el = a.length > 1 ? Element.of(a[1]) : a.length == 1 ? Element.of(a[0]) : null;
        Land l = null; for (Land x : lands) if (x.el == el) l = x;
        if (a.length > 0 && s.hasPermission("pisancore.admin")) switch (a[0].toLowerCase(Locale.ROOT)) {
            case "kur" -> { // yonetici: araziyi yeniden yapar (geri alinamaz)
                if (l == null) { s.sendMessage("§e/bosslar kur <ates|buz|toprak|firtina>"); return true; }
                Land t = l; new BossTerrain(plugin, l).start(m -> { s.sendMessage(m); plugin.getLogger().info(ChatColor.stripColor(m)); }, a.length > 2 ? Integer.parseInt(a[2]) : 25, () -> { save(); plugin.getLogger().info("Boss topragi hazir: " + t.el.id); });
                return true;
            }
            case "cagir" -> { if (l != null && l.ready) { l.next = 0; save(); world.getChunkAt(l.x >> 4, l.z >> 4); spawn(l); } return true; }
            case "bitir" -> { if (l != null && l.boss != null) l.boss.kill(s instanceof Player p ? p : null); return true; }
            case "liste" -> { for (Mob3 m : mobs.values()) s.sendMessage(m.land.el.id + " Sv" + m.level + " " + m.b.name + " can " + Math.round(m.e.getHealth()) + " merkeze " + Math.round(Math.hypot(m.e.getX() - m.land.x, m.e.getZ() - m.land.z)) + (m.called ? " (cagrildi)" : "")); return true; }
            case "kapi" -> { for (Land x : lands) { world.getChunkAt(x.x >> 4, x.z + 40 >> 4); Location g = gate(x); s.sendMessage(x.el.id + " kapi " + g.getBlockX() + " " + g.getBlockY() + " " + g.getBlockZ() + " (arena " + x.y + ", " + (g.getBlockZ() - x.z) + " blok)"); } return true; }
            case "yaratik" -> { if (l != null && s instanceof Player p) for (Beast b : l.el.beasts) creature(l, b, p.getLocation().add(p.getLocation().getDirection().setY(0).normalize().multiply(5)), a.length > 2 ? Math.max(1, Math.min(5, Integer.parseInt(a[2]))) : 1, false); return true; }
            default -> { }
        }
        if (!(s instanceof Player p)) return true;
        if (l != null) go(p, l); else open(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        List<String> o = new ArrayList<>();
        for (Element e : Element.values()) o.add(e.id);
        if (a.length == 1 && s.hasPermission("pisancore.admin")) o.addAll(List.of("kur", "cagir", "bitir", "yaratik", "liste"));
        return a.length > 2 ? List.of() : o.stream().filter(x -> x.startsWith(a[a.length - 1].toLowerCase(Locale.ROOT))).toList();
    }
}
