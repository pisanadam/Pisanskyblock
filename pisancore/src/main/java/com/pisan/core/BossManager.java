package com.pisan.core;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Boss etkinligi: belirli araliklarla (varsayilan 3 saat) arenada guclu bir boss cikar.
 * Skyblock ve SMP'nin arenasi, bossu, zamani ve odulleri ayridir; /boss oyuncunun modundaki arenaya goturur. En cok hasar verenler odul alir.
 */
public final class BossManager implements Listener, CommandExecutor, TabCompleter {

    private static final String SKY_WORLD = "pisan_arena", SMP_WORLD = "pisan_arena_smp";

    /** Arena dunyasiysa ait oldugu mod, degilse null. */
    static String arenaMode(World w) {
        return w.getName().equals(SKY_WORLD) ? InventoryManager.SKY : w.getName().equals(SMP_WORLD) ? InventoryManager.SMP : null;
    }

    private static final int Y = 100, R = 24;

    private final PisanCore plugin;
    private final String mode, WORLD;
    private final NamespacedKey TAG;
    private World world;
    private LivingEntity boss;
    private BossBar bar;
    private final Map<UUID, Double> damage = new HashMap<>();
    private final List<Entity> minions = new ArrayList<>();
    private long nextSpawn, bossStarted;
    private boolean warned5, warned1;
    private int tick;
    // ---- 3B dev (paketi olanlara)
    private Rig rig;
    private int frame, actAt = -100;
    private String act = "";
    private double walk;

    public BossManager(PisanCore plugin, String mode) {
        this.plugin = plugin;
        this.mode = mode;
        this.WORLD = InventoryManager.SMP.equals(mode) ? SMP_WORLD : SKY_WORLD;
        this.TAG = new NamespacedKey(plugin, "boss");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private ConfigurationSection cfg() { return plugin.getConfig().getConfigurationSection("boss"); }
    private String bossName() { return PisanCore.color(cfg().getString("name", "&4&lPisan Devi")); }
    public boolean active() { return boss != null && boss.isValid(); }
    public boolean isArena(World w) { return w != null && w.getName().equals(WORLD); }
    private Location spawn() { return new Location(world, 0.5, Y + 1, R - 4.5, 180, 0); }
    private Location center() { return new Location(world, 0.5, Y + 1, 0.5); }

    // ======================= kurulum =======================
    public void init() {
        world = Bukkit.getWorld(WORLD);
        boolean fresh = world == null;
        if (fresh) world = new WorldCreator(WORLD).generator(new ChunkGenerator() { }).generateStructures(false).createWorld();
        world.setPVP(false);
        world.setDifficulty(Difficulty.HARD);
        world.setGameRule(GameRule.KEEP_INVENTORY, true);
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(GameRule.DO_FIRE_TICK, false);
        world.setGameRule(GameRule.MOB_GRIEFING, false);
        world.setTime(18000);
        world.setStorm(false);
        for (int cx = -2; cx <= 1; cx++) for (int cz = -2; cz <= 1; cz++) world.setChunkForceLoaded(cx, cz, true);
        if (fresh || world.getBlockAt(0, Y, 0).getType() != Material.CHISELED_POLISHED_BLACKSTONE) build();
        world.setSpawnLocation(spawn());
        // eski (yeniden baslatmadan kalan) boss / minyonlari temizle
        for (Entity e : world.getEntities()) if (e.getPersistentDataContainer().has(TAG, PersistentDataType.BYTE)) e.remove();
        // iki modun bosslari ayni anda cikmasin: SMP yarim aralik once baslar
        nextSpawn = System.currentTimeMillis() + cfg().getLong("interval-minutes", 180) * (InventoryManager.SMP.equals(mode) ? 30_000L : 60_000L);
        bar = Bukkit.createBossBar(bossName(), BarColor.RED, BarStyle.SEGMENTED_10);
        bar.setVisible(false);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::animate, 20L, 2L);
    }

    private void set(int x, int y, int z, Material m) { world.getBlockAt(x, y, z).setType(m, false); }

    private void build() {
        for (int x = -R - 2; x <= R + 2; x++) for (int z = -R - 2; z <= R + 2; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d > R + 0.5) continue;
            set(x, Y, z, d < 3 ? Material.CHISELED_POLISHED_BLACKSTONE : ((x * 7 + z * 13) & 3) == 0 ? Material.CRACKED_POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE_BRICKS);
            set(x, Y - 1, z, Material.BLACKSTONE);
            if (d > R - 0.5) for (int y = Y + 1; y <= Y + 5; y++) set(x, y, z, y == Y + 5 ? Material.CRYING_OBSIDIAN : Material.POLISHED_BLACKSTONE_BRICK_WALL);
        }
        set(0, Y, 0, Material.CHISELED_POLISHED_BLACKSTONE);
        for (int a = 0; a < 360; a += 45) {
            int x = (int) Math.round((R - 3) * Math.cos(Math.toRadians(a))), z = (int) Math.round((R - 3) * Math.sin(Math.toRadians(a)));
            for (int y = Y + 1; y <= Y + 3; y++) set(x, y, z, Material.POLISHED_BLACKSTONE);
            set(x, Y + 4, z, Material.SOUL_LANTERN);
            set(x, Y, z, Material.SHROOMLIGHT);
        }
    }

    // ======================= zamanlayici =======================
    private void tick() {
        long now = System.currentTimeMillis();
        if (!active()) {
            if (boss != null) boss = null;
            dropRig();
            long left = nextSpawn - now;
            if (left <= 300_000 && !warned5) { warned5 = true; announce("&e5 dakika sonra &cboss &eçıkacak! &f/boss &eile arenaya gel."); }
            if (left <= 60_000 && !warned1) { warned1 = true; announce("&e1 dakika sonra &cboss &eçıkacak! &f/boss"); }
            if (left <= 0) spawnBoss();
            bar.setVisible(false);
            return;
        }
        // boss aktif
        tick++;
        if (now - bossStarted > cfg().getLong("time-limit-minutes", 15) * 60_000L) { fail(); return; }
        if (boss.getLocation().distanceSquared(center()) > (R - 2) * (R - 2) || boss.getLocation().getY() < Y - 2) { boss.eject(); boss.teleport(center()); }
        double max = boss.getAttribute(Attribute.MAX_HEALTH).getValue();
        bar.setProgress(Math.max(0, Math.min(1, boss.getHealth() / max)));
        bar.setTitle(bossName() + " §7" + (int) boss.getHealth() + "/" + (int) max);
        bar.setVisible(true);
        for (Player p : Bukkit.getOnlinePlayers()) { if (isArena(p.getWorld())) bar.addPlayer(p); else bar.removePlayer(p); }
        minions.removeIf(e -> !e.isValid());
        List<Player> near = world.getPlayers().stream().filter(p -> p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE).toList();
        if (near.isEmpty()) return;
        boolean enraged = boss.getHealth() / max < 0.3;
        if (tick % (enraged ? 5 : 8) == 0) ability(near, enraged);
    }

    private void ability(List<Player> near, boolean enraged) {
        int r = ThreadLocalRandom.current().nextInt(3);
        Location bl = boss.getLocation();
        switch (r) {
            case 0 -> { // yer sarsintisi
                act("yumruk");
                world.spawnParticle(Particle.EXPLOSION_EMITTER, bl, 1);
                plugin.pack().sound(bl, "dev_yumruk", Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.8f);
                for (Player p : near) if (p.getLocation().distanceSquared(bl) < 49) {
                    p.damage(enraged ? 10 : 7, boss);
                    Vector v = p.getLocation().toVector().subtract(bl.toVector()).setY(0); if (v.lengthSquared() < .01) v = new Vector(1, 0, 0); v = v.normalize().multiply(1.4).setY(0.8);
                    p.setVelocity(v);
                }
            }
            case 1 -> { // minyon cagir
                if (minions.size() >= 8) { ability(near, enraged); return; }
                act("kukreme");
                plugin.pack().sound(bl, "dev_kukreme", Sound.ENTITY_EVOKER_PREPARE_SUMMON, 2f, 0.9f);
                for (int i = 0; i < (enraged ? 4 : 3); i++) {
                    Location l = bl.clone().add(ThreadLocalRandom.current().nextDouble(-4, 4), 0, ThreadLocalRandom.current().nextDouble(-4, 4));
                    if (l.getBlock().getType().isSolid()) l = bl.clone();
                    Class<? extends Monster> cls = i % 2 == 0 ? Zombie.class : Skeleton.class;
                    Monster m = world.spawn(l, cls);
                    m.getPersistentDataContainer().set(TAG, PersistentDataType.BYTE, (byte) 2);
                    m.setCustomName(PisanCore.color("&cBoss Minyonu"));
                    m.setRemoveWhenFarAway(false);
                    if (m instanceof Zombie z) z.setAdult();
                    minions.add(m);
                }
            }
            default -> { // ates topu yagmuru
                act("ates");
                world.playSound(bl, Sound.ENTITY_BLAZE_SHOOT, 1.5f, 0.7f);
                for (Player p : near) {
                    Vector dir = p.getEyeLocation().toVector().subtract(boss.getEyeLocation().toVector()); if (dir.lengthSquared() < 1e-6) continue; dir.normalize();
                    SmallFireball f = boss.launchProjectile(SmallFireball.class, dir.multiply(1.2));
                    f.setShooter(boss);
                }
            }
        }
    }

    private void announce(String msg) { plugin.broadcast(mode, pre() + PisanCore.color(msg)); }

    public void spawnBoss() {
        if (active()) return;
        damage.clear();
        warned5 = warned1 = false;
        tick = 0;
        nextSpawn = System.currentTimeMillis() + cfg().getLong("interval-minutes", 180) * 60_000L;
        EntityType type;
        try { type = EntityType.valueOf(cfg().getString("entity", "WITHER_SKELETON")); } catch (IllegalArgumentException ex) { type = EntityType.WITHER_SKELETON; }
        Entity e = world.spawnEntity(center(), type);
        if (!(e instanceof LivingEntity le)) { e.remove(); return; }
        boss = le;
        le.getPersistentDataContainer().set(TAG, PersistentDataType.BYTE, (byte) 1);
        le.setCustomName(bossName());
        le.setCustomNameVisible(true);
        le.setRemoveWhenFarAway(false);
        le.setPersistent(false);
        attr(le, Attribute.MAX_HEALTH, cfg().getDouble("health", 1024));
        le.setHealth(le.getAttribute(Attribute.MAX_HEALTH).getValue());
        attr(le, Attribute.ATTACK_DAMAGE, cfg().getDouble("damage", 14));
        attr(le, Attribute.KNOCKBACK_RESISTANCE, 1.0);
        attr(le, Attribute.ARMOR, 12);
        attr(le, Attribute.MOVEMENT_SPEED, 0.3);
        attr(le, Attribute.FOLLOW_RANGE, 48);
        try { attr(le, Attribute.SCALE, cfg().getDouble("scale", 2.2)); } catch (Throwable ignored) { }
        le.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, PotionEffect.INFINITE_DURATION, cfg().getInt("resistance", 1), false, false));
        le.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, false, false));
        if (le.getEquipment() != null) {
            le.getEquipment().setItemInMainHand(new ItemStack(Material.NETHERITE_SWORD));
            le.getEquipment().setItemInMainHandDropChance(0);
        }
        bossStarted = System.currentTimeMillis();
        buildRig();
        plugin.pack().sound(center(), "dev_kukreme", Sound.ENTITY_WITHER_SPAWN, 2f, 0.8f);
        world.strikeLightningEffect(center());
        announce("&c&l⚠ " + bossName() + " &c&larenaya indi! &f/boss &eile katıl, en çok hasar verenler ödül kazanır!");
    }

    private static void attr(LivingEntity e, Attribute a, double v) {
        AttributeInstance i = e.getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    // ======================= 3B dev =======================
    private void act(String a) { act = a; actAt = frame; }

    private void dropRig() { if (rig != null) { rig.remove(); rig = null; } plugin.pack().forget(boss); }

    private void buildRig() {
        dropRig();
        String type = InventoryManager.SMP.equals(mode) ? "boss_buzdev" : "boss_dev";
        if (!plugin.pack().enabled() || !PackManager.canVeil() || !Rig.exists(type)) return;
        rig = new Rig(type, boss.getLocation(), (float) (boss.getHeight() / 3.0), 2);
        rig.ride(boss);
        plugin.pack().veil(boss);
        plugin.pack().look(boss, org.bukkit.inventory.EquipmentSlot.HAND, new ItemStack(Material.AIR));
        act("kukreme");
    }

    /** Yuruyus, nefes ve saldiri hareketleri (2 tikte bir). */
    private void animate() {
        frame += 2;
        if (!active() || rig == null) return;
        if (!rig.valid()) { buildRig(); if (rig == null) return; }
        if (!rig.riding(boss)) { rig.ride(boss); if (!rig.riding(boss)) return; }
        rig.lift = (float) (boss.getY() - rig.any().getY());
        rig.yaw(boss instanceof LivingEntity le ? le.getBodyYaw() : boss.getYaw());
        rig.light(boss.getNoDamageTicks() > boss.getMaximumNoDamageTicks() - 5 ? 15 : 10); // vurulunca parlar
        double sp = Math.min(1, boss.getVelocity().setY(0).length() * 14), t = frame;
        walk += .28 + sp * .3;
        double s = Math.sin(walk) * 30 * sp, br = Math.sin(t * .08) * 2;
        int k = frame - actAt;
        // u: kollari kaldir -> indir (0..1..0)
        double up = k < 0 || k > 24 ? 0 : k < 8 ? k / 8.0 : k < 14 ? 1 - (k - 8) / 3.0 : -1 + (k - 14) / 10.0;
        boolean fist = act.equals("yumruk"), roar = act.equals("kukreme"), shoot = act.equals("ates");
        double open = roar && k < 34 ? 30 : shoot && k < 16 ? 14 : 3 + br;
        rig.pose(n -> switch (n) {
            case "govde" -> Rig.rot(fist ? -up * 16 : roar && k < 34 ? -12 : br, 0, Math.sin(walk) * 3 * sp, 0, Math.abs(Math.sin(walk)) * sp, 0);
            case "kafa" -> Rig.rot((roar && k < 34 ? -20 + Math.sin(t) * 3 : -br) * -1, Math.sin(t * .05) * 8, 0);
            case "cene" -> Rig.rot(-open, Math.sin(t * .05) * 8, 0);
            case "kolsag", "kolsol" -> { int m = n.equals("kolsag") ? 1 : -1;
                yield fist ? Rig.rot(up * 150 + (k > 24 ? s * m : 0), 0, 0) : roar && k < 34 ? Rig.rot(20, 0, m * 38) : shoot && k < 16 ? Rig.rot(m > 0 ? 95 : 10, 0, 0) : Rig.rot(s * m + br, 0, m * 4); }
            case "bacaksag" -> Rig.rot(-s, 0, 0);
            case "bacaksol" -> Rig.rot(s, 0, 0);
            default -> Rig.Pose.ZERO;
        }, 3);
    }

    private void fail() {
        dropRig();
        if (boss != null) boss.remove();
        boss = null;
        clearMinions();
        bar.setVisible(false);
        bar.removeAll();
        announce("&7" + bossName() + " &7yenilmedi ve arenadan çekildi. Bir dahakine!");
        damage.clear();
    }

    private void clearMinions() { for (Entity m : minions) m.remove(); minions.clear(); }

    // ======================= olaylar =======================
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (boss == null || !e.getEntity().equals(boss)) return;
        Player p = e.getDamager() instanceof Player x ? x
                : e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player x ? x : null;
        if (p != null) damage.merge(p.getUniqueId(), Math.min(e.getFinalDamage(), boss.getHealth()), Double::sum);
    }

    // boss / minyonlar birbirine ve kendine zarar vermesin
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFriendly(EntityDamageByEntityEvent e) {
        if (!isArena(e.getEntity().getWorld()) || e.getEntity() instanceof Player) return;
        Entity d = e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Entity s ? s : e.getDamager();
        if (d.getPersistentDataContainer().has(TAG, PersistentDataType.BYTE)) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (!e.getEntity().getPersistentDataContainer().has(TAG, PersistentDataType.BYTE)) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        if (boss == null || !e.getEntity().equals(boss)) return;
        collapse();
        boss = null;
        clearMinions();
        bar.setVisible(false);
        bar.removeAll();
        world.strikeLightningEffect(e.getEntity().getLocation());
        reward();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Player p : world.getPlayers()) sendBack(p);
        }, 30 * 20L);
    }

    /** Olunce dev dizlerinin ustune cokup yere devrilir. */
    private void collapse() {
        Rig r = rig;
        Location at = boss.getLocation();
        rig = null;
        plugin.pack().forget(boss);
        if (r == null) return;
        for (var d : r.displays()) d.leaveVehicle();
        r.lift = 0; r.move(at);
        r.pose(n -> n.startsWith("bacak") ? Rig.rot(-80, 0, 0, 0, -10, 0) : n.startsWith("kol") ? Rig.rot(50, 0, n.endsWith("sag") ? 30 : -30, 0, -14, -4) : n.equals("govde") ? Rig.rot(-38, 0, 0, 0, -14, 0) : Rig.rot(-45, 0, 0, 0, -16, -10), 24);
        plugin.pack().sound(at, "dev_kukreme", Sound.ENTITY_WITHER_DEATH, 2f, 0.7f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> { for (var d : r.displays()) world.spawnParticle(Particle.LARGE_SMOKE, d.getLocation().add(0, 1, 0), 30, 1.2, .8, 1.2, .02); r.remove(); }, 60L);
    }

    private void reward() {
        double total = damage.values().stream().mapToDouble(Double::doubleValue).sum();
        List<Map.Entry<UUID, Double>> top = new ArrayList<>(damage.entrySet());
        top.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        announce("&a&l✔ " + bossName() + " &a&lyenildi!");
        List<Map<?, ?>> tops = cfg().getMapList("rewards.top");
        for (int i = 0; i < top.size(); i++) {
            UUID id = top.get(i).getKey();
            double pct = total <= 0 ? 0 : 100 * top.get(i).getValue() / total;
            double coins; String key;
            if (i < tops.size()) {
                coins = ((Number) tops.get(i).get("coins")).doubleValue();
                key = tops.get(i).get("key") == null ? null : String.valueOf(tops.get(i).get("key"));
                if (i < 3) plugin.broadcast(mode, PisanCore.color(" &e" + (i + 1) + ". &f" + plugin.store().name(id) + " &8- &c" + String.format(Locale.ROOT, "%.1f", pct) + "% hasar"));
            } else if (pct >= cfg().getDouble("rewards.participant.min-percent", 2)) {
                coins = cfg().getDouble("rewards.participant.coins", 2000);
                key = cfg().getString("rewards.participant.key");
            } else continue;
            plugin.store().deposit(id, mode, coins);
            if (key != null) plugin.giveKey(id, mode, key, 1);
            Player p = plugin.in(mode, id);
            if (p != null) p.sendMessage(pre() + "§aBoss ödülün: §6+" + PisanCore.fmt(coins) + " Coin" + (key == null ? "" : " §8+ §e1 anahtar"));
        }
        if (!top.isEmpty() && plugin.clans() != null) plugin.clans().addPoints(mode, top.get(0).getKey(), plugin.getConfig().getLong("clans.points.boss", 30));
        damage.clear();
    }

    private void sendBack(Player p) {
        plugin.lobby().teleport(p, InventoryManager.SMP.equals(mode) ? LobbyManager.Area.SMP : LobbyManager.Area.SKY);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent e) {
        if (isArena(e.getPlayer().getWorld())) e.setRespawnLocation(spawn());
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (isArena(e.getTo().getWorld()) && e.getTo().getY() < Y - 30) { e.getPlayer().setFallDistance(0); e.getPlayer().teleport(spawn()); }
    }

    private boolean bypass(Player p) { return p.hasPermission("pisancore.admin") && p.getGameMode() == GameMode.CREATIVE; }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { if (isArena(e.getBlock().getWorld()) && !bypass(e.getPlayer())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) { if (isArena(e.getBlock().getWorld()) && !bypass(e.getPlayer())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) { if (isArena(e.getBlock().getWorld()) && !bypass(e.getPlayer())) e.setCancelled(true); }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) { if (isArena(e.getLocation().getWorld())) e.blockList().clear(); }

    // ======================= komut =======================
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String want = a.length >= 2 && s.hasPermission("pisancore.admin") ? InventoryManager.parseMode(a[1]) : null;
        if (want == null) want = s instanceof Player x ? plugin.store().mode(x.getUniqueId()) : mode;
        return plugin.boss(want).run(s, a);
    }

    private boolean run(CommandSender s, String[] a) {
        if (a.length >= 1 && s.hasPermission("pisancore.admin")) {
            switch (a[0].toLowerCase(Locale.ROOT)) {
                case "baslat", "start" -> { spawnBoss(); return true; }
                case "durdur", "stop" -> { if (active()) fail(); return true; }
                case "yenidenkur" -> { build(); s.sendMessage(pre() + "§aArena yeniden kuruldu."); return true; }
                default -> { }
            }
        }
        if (!(s instanceof Player p)) return true;
        if (a.length >= 1 && (a[0].equalsIgnoreCase("ayril") || a[0].equalsIgnoreCase("çık") || a[0].equalsIgnoreCase("cik"))) {
            if (isArena(p.getWorld())) sendBack(p);
            return true;
        }
        long left = nextSpawn - System.currentTimeMillis();
        if (!active() && left > 300_000) {
            p.sendMessage(pre() + "§7Sonraki boss: §f" + Util.time(left / 1000) + " §7sonra. §8(5 dk kala arena açılır)");
            return true;
        }
        if (plugin.combat() != null && plugin.combat().inCombat(p)) { p.sendMessage(pre() + "§cSavaştayken ışınlanamazsın."); return true; }
        p.setFallDistance(0);
        p.teleportAsync(spawn()).thenAccept(ok -> {
            if (ok) p.sendMessage(pre() + "§cBoss arenasına geldin! §7Burada ölürsen eşyaların düşmez. §e/boss ayril §7ile çık.");
        });
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 2 && s.hasPermission("pisancore.admin")) return List.of("sky", "smp");
        if (a.length != 1) return List.of();
        List<String> out = new ArrayList<>(List.of("ayril"));
        if (s.hasPermission("pisancore.admin")) out.addAll(List.of("baslat", "durdur", "yenidenkur"));
        return out.stream().filter(x -> x.startsWith(a[0].toLowerCase(Locale.ROOT))).toList();
    }
}
