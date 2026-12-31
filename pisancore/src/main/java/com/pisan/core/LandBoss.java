package com.pisan.core;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.data.BlockData;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.*;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/**
 * Element bossunun bir dovusu. Tum saldirilar once yerde kirmizi daireyle gosterilir: kacan hasar almaz.
 * Can sunucu sinirindan (1024) buyuk olabildigi icin burada ayrica tutulur.
 */
final class LandBoss {
    private static final int RISE = 60;
    private final BossLands bl;
    private final BossLands.Land land;
    private final BossLands.Element el;
    private final World w;
    private final Location c;
    private final Random r = new Random();
    final Mob body;
    double hp, max;
    private final BossBar bar;
    private final Map<UUID, Double> damage = new HashMap<>();
    private final TextDisplay label;
    private Rig rig;
    private final List<Tele> teles = new ArrayList<>();
    private final List<Wave> waves = new ArrayList<>();
    private final Set<Entity> props = new HashSet<>();
    private int start = -1, now, next = RISE + 50, alone, actAt = -200, hurtAt = -99, busy, last = -1;
    private String act = "dogus";
    private double walk;
    private float facing = 180;
    private boolean rage, over;

    private record Tele(Location at, double rad, int from, int to, Runnable hit) { }
    private static final class Wave { final Location at; double rad = 2; final Set<UUID> done = new HashSet<>(); Wave(Location at) { this.at = at; } }

    LandBoss(BossLands bl, BossLands.Land land) {
        this.bl = bl; this.land = land; this.el = land.el; this.w = bl.world(); this.c = land.center(w);
        max = hp = need();
        body = (Mob) w.spawn(c, el.base.getEntityClass(), x -> {
            Mob m = (Mob) x;
            m.getPersistentDataContainer().set(bl.TAG, org.bukkit.persistence.PersistentDataType.STRING, el.id);
            m.setPersistent(false); m.setRemoveWhenFarAway(false); m.setSilent(true); m.setCanPickupItems(false);
            if (m instanceof Zombie z) z.setAdult();
            if (m.getEquipment() != null) m.getEquipment().clear();
            BossLands.attr(m, Attribute.MAX_HEALTH, 200); m.setHealth(200);
            BossLands.attr(m, Attribute.ARMOR, 0); BossLands.attr(m, Attribute.KNOCKBACK_RESISTANCE, 1); BossLands.attr(m, Attribute.SCALE, el.size);
            BossLands.attr(m, Attribute.MOVEMENT_SPEED, .25); BossLands.attr(m, Attribute.STEP_HEIGHT, 1.2); BossLands.attr(m, Attribute.FOLLOW_RANGE, 48);
        });
        Bukkit.getMobGoals().removeAllGoals(body);
        bar = Bukkit.createBossBar(el.title(), el.bar, BarStyle.SEGMENTED_10);
        buildRig();
        label = w.spawn(c, TextDisplay.class, d -> {
            d.setPersistent(false); d.setBillboard(Display.Billboard.CENTER); d.setDefaultBackground(false); d.setBackgroundColor(Color.fromARGB(0)); d.setShadowed(true); d.setBrightness(new Display.Brightness(15, 15)); d.setTeleportDuration(3); d.setViewRange(1.5f);
        });
        bl.plugin.pack().sound(c, "dev_kukreme", el.roar, 3f, .6f);
    }

    /** Kalabaliga gore can. */
    private double need() { int n = Math.max(1, Math.min(8, bl.near(c, 40).size())); return bl.cfg("health", 2000) * (1 + bl.cfg("health-per-player", .4) * (n - 1)); }

    private void buildRig() {
        if (rig != null) rig.remove();
        rig = null;
        if (!bl.plugin.pack().enabled() || !PackManager.canVeil() || !Rig.exists(el.rig)) return;
        rig = new Rig(el.rig, body.getLocation(), 1.6f, 2);
        for (var d : rig.displays()) d.setBrightness(new Display.Brightness(4, 15)); // gece de secilsin; blok isigi sari tonlu oldugu icin dusuk
        rig.ride(body);
        bl.plugin.pack().veil(body);
    }

    void remove() {
        over = true; bar.removeAll(); label.remove();
        if (rig != null) rig.remove();
        bl.plugin.pack().forget(body); body.remove();
        for (Entity e : props) e.remove();
    }

    // ======================= hasar =======================
    double hurt(Player p, double d) {
        if (over || now < RISE) return 0;
        if (p.getLocation().distanceSquared(c) > 40 * 40) { p.sendActionBar("§cBossa arenanın dışından vuramazsın, yaklaş!"); return 0; }
        d = Math.min(d, max * .04); // tek vurusta oldurme (topuz vb.) olmasin
        double real = Math.min(d, hp);
        hp -= d; hurtAt = now;
        damage.merge(p.getUniqueId(), real, Double::sum);
        if (r.nextInt(3) == 0) w.playSound(body.getLocation(), el.debris == Material.PACKED_ICE || el.debris == Material.AMETHYST_BLOCK ? Sound.BLOCK_GLASS_BREAK : Sound.BLOCK_BASALT_BREAK, 1.2f, .6f);
        if (hp <= 0) Bukkit.getScheduler().runTask(bl.plugin, this::die);
        return d;
    }
    void kill(Player p) { if (p != null) damage.merge(p.getUniqueId(), hp, Double::sum); hp = 0; die(); }

    private void die() {
        if (over) return;
        over = true;
        Location at = body.getLocation();
        bar.removeAll(); label.remove(); teles.clear(); waves.clear();
        for (Entity e : props) e.remove();
        bl.plugin.pack().forget(body);
        Rig g = rig;
        if (g != null) { // parcalara ayrilip dagilir
            for (var d : g.displays()) d.leaveVehicle();
            g.lift = 0; g.move(at); g.yaw(facing); g.tint(Color.fromRGB(0x9a9a9a));
            g.pose(n -> n.startsWith("bacak") ? Rig.rot(-60, 0, 0, 0, -8, 0) : n.equals("govde") ? Rig.rot(-14, 0, 8, 0, -8, 0) : Rig.rot(-12, 0, 0, 0, -8, -4), 14);
            Bukkit.getScheduler().runTaskLater(bl.plugin, () -> { w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2f, .5f); w.spawnParticle(Particle.EXPLOSION_EMITTER, at.clone().add(0, 2.5, 0), 2, 1, 1, 1);
                g.pose(n -> { int h = Math.abs((n + el.id).hashCode()); double a = h % 360, k = 14 + h % 13; return Rig.rot(70 + h % 50, a, h % 90, Math.cos(a) * k, n.startsWith("bacak") ? -12 : n.equals("govde") ? -20 : -32, Math.sin(a) * k); }, 14); debris(at, 14); }, 18L);
            Bukkit.getScheduler().runTaskLater(bl.plugin, () -> { for (var d : g.displays()) w.spawnParticle(Particle.LARGE_SMOKE, d.getLocation().add(0, 1, 0), 20, 1.8, .5, 1.8, .02); g.remove(); }, 90L);
        } else { w.spawnParticle(Particle.EXPLOSION_EMITTER, at.clone().add(0, 2, 0), 3, 1, 1, 1); debris(at, 14); }
        bl.plugin.pack().sound(at, "dev_kukreme", Sound.ENTITY_WITHER_DEATH, 3f, .5f);
        body.remove();
        bl.slain(land, damage);
    }

    // ======================= akis (2 tikte bir) =======================
    boolean tick(int frame) {
        if (over) return false;
        if (start < 0) start = frame;
        now = frame - start;
        if (!body.isValid()) { remove(); return false; }
        List<Player> ps = bl.near(c, 38);
        if (ps.isEmpty()) { if ((alone += 2) > 20 * 45) { remove(); return false; } } else alone = 0; // herkes gittiyse uykuya doner, odul yok
        body.setHealth(200);
        Location at = body.getLocation();
        if (at.distanceSquared(c) > 24 * 24 || Math.abs(at.getY() - c.getY()) > 5) { body.eject(); body.teleport(c); }
        if (now % 20 == 0) {
            double n = need(); if (n > max) { hp *= n / max; max = n; }
            for (Player p : w.getPlayers()) if (p.getLocation().distanceSquared(c) < 60 * 60) bar.addPlayer(p); else bar.removePlayer(p);
        }
        if (!rage && hp < max * .3) { rage = true; act("kukreme", 40); next = now + 50; bl.plugin.pack().sound(at, "dev_kukreme", el.roar, 3f, .5f); w.spawnParticle(Particle.EXPLOSION_EMITTER, at.clone().add(0, 2, 0), 1); }
        bar.setProgress(Math.max(0, Math.min(1, now < RISE ? now / (double) RISE : hp / max)));
        bar.setTitle(el.title() + (rage ? " §4(ÖFKELİ)" : "") + " §f" + PisanCore.fmt(Math.ceil(Math.max(0, hp))) + "/" + PisanCore.fmt(max));
        if (now % 4 == 0) label(at);

        if (now < RISE) rise();
        else { // hedef, yuruyus, saldiri
            Player t = null; double best = Double.MAX_VALUE;
            for (Player p : ps) { double d = p.getLocation().distanceSquared(at); if (d < best) { best = d; t = p; } }
            if (t != null) {
                Vector v = t.getLocation().toVector().subtract(at.toVector());
                if (now > busy) {
                    float want = (float) Math.toDegrees(Math.atan2(-v.getX(), v.getZ())), diff = ((want - facing) % 360 + 540) % 360 - 180;
                    facing += Math.max(-14, Math.min(14, diff));
                    if (best > 14 && now % 6 == 0) body.getPathfinder().moveTo(t.getLocation(), rage ? 1.35 : 1.0); else if (best <= 14) body.getPathfinder().stopPathfinding();
                    if (now >= next) attack(t, ps, Math.sqrt(best));
                } else body.getPathfinder().stopPathfinding();
            }
        }
        teles(ps); waves(ps); pose();
        return true;
    }

    private void label(Location at) {
        int n = (int) Math.round(14 * Math.max(0, hp) / max);
        label.setText(el.title() + (rage ? "\n§4§l(ÖFKELİ)" : "") + "\n§c" + "█".repeat(n) + "§8" + "█".repeat(14 - n) + "\n§f" + PisanCore.fmt(Math.ceil(Math.max(0, hp))) + "/" + PisanCore.fmt(max));
        label.teleport(at.clone().add(0, (el == BossLands.Element.TOPRAK ? 6.9 : 6.3) - Math.max(0, RISE - now) * .08, 0));
    }

    private void rise() {
        for (int i = 0; i < 26; i++) { double a = i / 26.0 * Math.PI * 2 + now * .03; w.spawnParticle(Particle.DUST, c.clone().add(Math.cos(a) * 4.5, .15, Math.sin(a) * 4.5), 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(el.rgb), 1.8f)); }
        w.spawnParticle(Particle.BLOCK, c.clone().add(0, .2, 0), 24, 1.8, .2, 1.8, el.debris.createBlockData());
        if (now % 8 == 0) w.playSound(c, Sound.BLOCK_DEEPSLATE_BREAK, 2f, .5f);
        if (now == RISE - 2) { bl.plugin.pack().sound(c, "dev_kukreme", el.roar, 3f, .7f); act("kukreme", 34); ring(c, 12, 0, .9); }
    }

    // ======================= saldirilar =======================
    private void act(String a, int ticks) { act = a; actAt = now; busy = now + ticks; }
    private Location ground(Location l) { Location g = l.clone(); g.setY(c.getY()); return g; }
    private void tele(Location at, double rad, int ticks, Runnable hit) { teles.add(new Tele(ground(at), rad, now, now + ticks, hit)); }

    private void attack(Player t, List<Player> ps, double dist) {
        int k; do { k = r.nextInt(5); } while (k == last || k == 0 && dist > 9 || k == 1 && dist > 6 || k == 2 && bl.summoned(land) > 4);
        last = k;
        next = now + (rage ? 56 : 84);
        Location at = body.getLocation(), front = at.clone().add(-Math.sin(Math.toRadians(facing)) * 3.6, 0, Math.cos(Math.toRadians(facing)) * 3.6);
        switch (k) {
            case 0 -> { // iki yumruk yere
                act("ez", 42);
                tele(front, 6, 26, () -> { boom(front); hit(front, 6, 14, .75, null); debris(front, 9); });
            }
            case 1 -> { // savurma
                act("savur", 30);
                tele(front, 4.4, 16, () -> { w.playSound(front, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 2f, .5f); w.spawnParticle(Particle.SWEEP_ATTACK, front.clone().add(0, 1.4, 0), 8, 2, .4, 2); hit(front, 4.4, 10, .45, null); });
            }
            case 2 -> { // kukre ve yaratik cagir
                act("kukreme", 40);
                bl.plugin.pack().sound(at, "dev_kukreme", el.roar, 3f, .8f);
                ring(at, 8, 0, .8);
                for (Player p : ps) if (p.getLocation().distanceSquared(at) < 64) push(p, at, 1.1, .35);
                for (int i = 0; i < (rage ? 4 : 3); i++) { double a = r.nextDouble() * Math.PI * 2; Location l = c.clone().add(Math.cos(a) * 15, 0, Math.sin(a) * 15); BossLands.Beast b = el.beasts[i % 2]; Bukkit.getScheduler().runTaskLater(bl.plugin, () -> { if (!over) bl.creature(land, b, l, rage ? 3 : 2, true); }, 14L + i * 4L); }
            }
            case 3 -> one(t, ps, at);
            default -> two(t, ps, at);
        }
    }

    private void one(Player t, List<Player> ps, Location at) {
        switch (el) {
            case ATES -> { // lav toplari
                act("at", 34);
                for (int i = 0; i < (rage ? 6 : 4); i++) {
                    Location to = ground((i < ps.size() ? ps.get(i) : t).getLocation()); if (i >= ps.size()) to.add(r.nextDouble(-6, 6), 0, r.nextDouble(-6, 6));
                    int fly = 34 + i * 6;
                    ball(at.clone().add(0, 5, 0), to, Material.MAGMA_BLOCK, 1.3f, fly);
                    tele(to, 3.4, fly, () -> { w.spawnParticle(Particle.LAVA, to, 26, 1, .3, 1); w.playSound(to, Sound.ENTITY_GENERIC_EXPLODE, 1.3f, 1.1f); hit(to, 3.4, 10, .4, p -> p.setFireTicks(80)); burn(to); });
                }
            }
            case BUZ -> { // yerden ilerleyen buz dikenleri
                act("ez", 40);
                Vector v = t.getLocation().toVector().subtract(at.toVector()).setY(0); if (v.lengthSquared() < 1) v = new Vector(0, 0, 1); v.normalize();
                for (int s = rage ? -1 : 0; s <= (rage ? 1 : 0); s++) { Vector q = v.clone().rotateAroundY(s * .5);
                    for (int i = 1; i <= 7; i++) { Location p = at.clone().add(q.clone().multiply(i * 2.7)); tele(p, 2.1, 20 + i * 4, () -> { spike(p); hit(p, 2.1, 10, .5, this::freeze); }); } }
            }
            case TOPRAK -> { // zipla: yerde ilerleyen deprem dalgasi
                act("ez", 44);
                tele(at, 3.4, 24, () -> { boom(at); hit(at, 3.4, 12, .8, null); waves.add(new Wave(ground(at))); if (rage) Bukkit.getScheduler().runTaskLater(bl.plugin, () -> { if (!over) waves.add(new Wave(ground(at))); }, 16L); });
                for (Player p : ps) p.sendActionBar("§e§lDeprem dalgası gelince ZIPLA!");
            }
            default -> { // yildirimlar
                act("at", 36);
                for (int i = 0; i < (rage ? 9 : 6); i++) { Location to = ground(i < ps.size() * 2 ? ps.get(i / 2).getLocation() : t.getLocation()).add(i % 2 == 0 ? 0 : r.nextDouble(-7, 7), 0, i % 2 == 0 ? 0 : r.nextDouble(-7, 7)); tele(to, 2.7, 26 + i * 4, () -> { w.strikeLightningEffect(to); w.spawnParticle(Particle.ELECTRIC_SPARK, to, 40, 1, .6, 1, .3); hit(to, 2.7, 10, .35, null); }); }
            }
        }
    }

    private void two(Player t, List<Player> ps, Location at) {
        switch (el) {
            case ATES -> { // halka halka patlayan yer
                act("kukreme", 44);
                for (int h = 0; h < 2; h++) for (int i = 0; i < 6 + h * 4; i++) { double a = i * Math.PI * 2 / (6 + h * 4) + h * .3, d = 6.5 + h * 6; Location p = at.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d); tele(p, 2.3, 26 + h * 14, () -> { w.spawnParticle(Particle.FLAME, p.clone().add(0, .5, 0), 40, .6, 1.3, .6, .06); w.spawnParticle(Particle.LAVA, p, 8, .5, .2, .5); w.playSound(p, Sound.ENTITY_BLAZE_SHOOT, 1f, .6f); hit(p, 2.3, 9, .9, x -> x.setFireTicks(60)); }); }
            }
            case BUZ -> { // donma halkasi: uzaklas
                act("kukreme", 52);
                for (Player p : ps) p.sendActionBar("§b§lDonma geliyor, UZAKLAŞ!");
                tele(at, 10, 44, () -> { ring(at, 10, .3, 1.2); w.spawnParticle(Particle.SNOWFLAKE, at.clone().add(0, 1, 0), 300, 5, 1.2, 5, .1); w.playSound(at, Sound.BLOCK_GLASS_BREAK, 2f, .5f); hit(at, 10, 12, .2, p -> { freeze(p); p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 3)); }); });
            }
            case TOPRAK -> { // kokler yakalar + kaya
                act("at", 36);
                for (int i = 0; i < Math.min(5, ps.size() + (rage ? 2 : 1)); i++) {
                    Location to = ground((i < ps.size() ? ps.get(i) : t).getLocation()); if (i >= ps.size()) to.add(r.nextDouble(-5, 5), 0, r.nextDouble(-5, 5));
                    int fly = 36 + i * 5; ball(at.clone().add(0, 6, 0), to, Material.MOSSY_COBBLESTONE, 1.9f, fly);
                    tele(to, 3.6, fly, () -> { boom(to); debris(to, 6); hit(to, 3.6, 12, .4, p -> { p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 4)); w.spawnParticle(Particle.BLOCK, p.getLocation(), 40, .4, .3, .4, Material.MUDDY_MANGROVE_ROOTS.createBlockData()); }); });
                }
            }
            default -> { // cek ve patlat
                act("cek", 50);
                for (Player p : ps) p.sendActionBar("§d§lGirdap seni çekiyor, KAÇ!");
                for (int i = 0; i < 9; i++) Bukkit.getScheduler().runTaskLater(bl.plugin, () -> { if (over) return; for (Player p : bl.near(at, 16)) p.setVelocity(p.getVelocity().add(at.toVector().subtract(p.getLocation().toVector()).setY(0).normalize().multiply(.24))); w.playSound(at, Sound.ENTITY_BREEZE_INHALE, 1.6f, .7f); }, i * 4L);
                tele(at, 6.8, 44, () -> { w.strikeLightningEffect(at); ring(at, 6.8, .5, 1); hit(at, 6.8, 14, .95, null); });
            }
        }
    }

    // ======================= yardimcilar =======================
    private void hit(Location at, double rad, double dmg, double up, java.util.function.Consumer<Player> fx) {
        for (Player p : bl.near(at, rad + 3)) {
            Location l = p.getLocation(); if (Math.hypot(l.getX() - at.getX(), l.getZ() - at.getZ()) > rad || l.getY() - at.getY() > 3.2) continue;
            hurtPlayer(p, dmg * (rage ? 1.25 : 1));
            push(p, body.getLocation(), .7, up);
            if (fx != null) fx.accept(p);
        }
    }
    /** Tam Koruma IV'lu oyuncuya da hissedilsin: koruma buyusunun toplami arttikca vurus en cok iki katina cikar. */
    private void hurtPlayer(Player p, double dmg) {
        int prot = 0;
        for (var it : p.getInventory().getArmorContents()) if (it != null) prot += it.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.PROTECTION);
        p.damage(dmg * bl.cfg("damage", 1) * (1 + Math.min(16, prot) / 16.0), body);
    }
    private static void push(Player p, Location from, double k, double up) { Vector v = p.getLocation().toVector().subtract(from.toVector()).setY(0); if (v.lengthSquared() < .01) v = new Vector(1, 0, 0); p.setVelocity(v.normalize().multiply(k).setY(up)); }
    private void freeze(Player p) { p.setFreezeTicks(p.getMaxFreezeTicks() + 80); p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 50, 1)); }
    private void boom(Location l) { w.spawnParticle(Particle.EXPLOSION, l, 6, 2, .2, 2); w.spawnParticle(Particle.BLOCK, l.clone().add(0, .3, 0), 120, 2.6, .3, 2.6, el.debris.createBlockData()); bl.plugin.pack().sound(l, "dev_yumruk", Sound.ENTITY_GENERIC_EXPLODE, 2f, .7f); }
    private void ring(Location l, double rad, double y, double speed) { int n = (int) (rad * 7); for (int i = 0; i < n; i++) { double a = i * Math.PI * 2 / n; w.spawnParticle(Particle.CLOUD, l.clone().add(Math.cos(a) * 2, y + .2, Math.sin(a) * 2), 0, Math.cos(a), .02, Math.sin(a), speed * .6); } }

    private BlockDisplay prop(Location l, Material m, float s) {
        BlockData bd = m.createBlockData();
        BlockDisplay d = w.spawn(l, BlockDisplay.class, x -> { x.setBlock(bd); x.setPersistent(false); x.setTeleportDuration(2); x.setBrightness(new Display.Brightness(15, 15)); x.setTransformation(new Transformation(new Vector3f(-s / 2, 0, -s / 2), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf())); });
        props.add(d); return d;
    }
    private void gone(Entity d, long after) { Bukkit.getScheduler().runTaskLater(bl.plugin, () -> { d.remove(); props.remove(d); }, after); }

    /** Kavisli ucan kaya/lav topu. */
    private void ball(Location from, Location to, Material m, float s, int ticks) {
        BlockDisplay d = prop(from, m, s);
        new org.bukkit.scheduler.BukkitRunnable() { int t; @Override public void run() {
            t += 2; double k = t / (double) ticks;
            if (over || k >= 1 || !d.isValid()) { d.remove(); props.remove(d); cancel(); return; }
            Location l = from.clone().add(to.clone().subtract(from).toVector().multiply(k)); l.add(0, Math.sin(k * Math.PI) * 7, 0); d.teleport(l);
            w.spawnParticle(el == BossLands.Element.ATES ? Particle.FLAME : Particle.WHITE_ASH, l.clone().add(0, s / 2, 0), 5, .3, .3, .3, .01);
        } }.runTaskTimer(bl.plugin, 1L, 2L);
    }
    /** Yerden saga sola sicrayan bloklar. */
    private void debris(Location at, int n) {
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, k = 2.5 + r.nextDouble() * 4.5; float s = .35f + r.nextFloat() * .5f;
            BlockDisplay d = w.spawn(at.clone().add(0, .2, 0), BlockDisplay.class, x -> { x.setBlock(el.debris.createBlockData()); x.setPersistent(false); x.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf())); });
            float hx = (float) (Math.cos(a) * k), hz = (float) (Math.sin(a) * k), up = 1.6f + r.nextFloat() * 2.4f;
            Bukkit.getScheduler().runTaskLater(bl.plugin, () -> to(d, new Vector3f(hx * .55f, up, hz * .55f), s, a, 7), 2L);
            Bukkit.getScheduler().runTaskLater(bl.plugin, () -> to(d, new Vector3f(hx, -.1f, hz), s, a * 2, 7), 9L);
            Bukkit.getScheduler().runTaskLater(bl.plugin, () -> to(d, new Vector3f(hx, -s, hz), s, a * 2, 14), 30L);
            Bukkit.getScheduler().runTaskLater(bl.plugin, d::remove, 46L);
        }
    }
    private static void to(BlockDisplay d, Vector3f t, float s, double a, int ticks) { if (!d.isValid()) return; d.setInterpolationDelay(0); d.setInterpolationDuration(ticks); d.setTransformation(new Transformation(t, new Quaternionf().rotateXYZ((float) a, (float) a, 0), new Vector3f(s, s, s), new Quaternionf())); }

    private void spike(Location l) {
        w.playSound(l, Sound.BLOCK_GLASS_BREAK, 1.4f, .8f); w.spawnParticle(Particle.SNOWFLAKE, l.clone().add(0, .6, 0), 14, .5, .6, .5, .03);
        for (int i = 0; i < 3; i++) {
            float h = 1.6f + r.nextFloat() * 1.6f, th = .5f + r.nextFloat() * .3f; Location q = l.clone().add(r.nextDouble(-.9, .9), -h, r.nextDouble(-.9, .9)); q.setYaw(r.nextFloat() * 360);
            BlockDisplay d = w.spawn(q, BlockDisplay.class, x -> { x.setBlock((r.nextBoolean() ? Material.BLUE_ICE : Material.PACKED_ICE).createBlockData()); x.setPersistent(false); x.setBrightness(new Display.Brightness(15, 15)); x.setTransformation(new Transformation(new Vector3f(-th / 2, 0, -th / 2), new Quaternionf().rotateX((r.nextFloat() - .5f) * .6f), new Vector3f(th, h, th), new Quaternionf())); });
            props.add(d);
            Bukkit.getScheduler().runTaskLater(bl.plugin, () -> { if (!d.isValid()) return; Transformation t = d.getTransformation(); d.setInterpolationDelay(0); d.setInterpolationDuration(3); d.setTransformation(new Transformation(new Vector3f(t.getTranslation()).add(0, h, 0), t.getLeftRotation(), t.getScale(), t.getRightRotation())); }, 1L);
            gone(d, 34L);
        }
    }
    /** Lav topunun dustugu yer birkac saniye yanar. */
    private void burn(Location at) {
        new org.bukkit.scheduler.BukkitRunnable() { int t; @Override public void run() {
            if (over || (t += 5) > 80) { cancel(); return; }
            w.spawnParticle(Particle.FLAME, at.clone().add(0, .15, 0), 14, 1.4, .05, 1.4, .01); w.spawnParticle(Particle.DUST, at.clone().add(0, .1, 0), 10, 1.5, .02, 1.5, 0, new Particle.DustOptions(Color.fromRGB(0xff6a10), 1.6f));
            if (t % 20 == 0) for (Player p : bl.near(at, 2.6)) { p.damage(2, body); p.setFireTicks(40); }
        } }.runTaskTimer(bl.plugin, 5L, 5L);
    }

    private void teles(List<Player> ps) {
        List<Tele> due = new ArrayList<>();
        for (Iterator<Tele> it = teles.iterator(); it.hasNext(); ) {
            Tele t = it.next();
            if (now >= t.to) { it.remove(); due.add(t); continue; }
            double k = (now - t.from) / (double) (t.to - t.from);
            if ((now - t.from) % 4 == 0) circle(t.at, t.rad, 0xff1c1c, 1.5f, (int) (t.rad * 6));
            circle(t.at, t.rad * k, 0xff7a1c, 1.1f, (int) (t.rad * k * 4) + 1);
        }
        for (Tele t : due) t.hit.run();
    }
    private void circle(Location at, double rad, int rgb, float size, int n) { Particle.DustOptions o = new Particle.DustOptions(Color.fromRGB(rgb), size); for (int i = 0; i < n; i++) { double a = i * Math.PI * 2 / n; w.spawnParticle(Particle.DUST, at.getX() + Math.cos(a) * rad, at.getY() + .12, at.getZ() + Math.sin(a) * rad, 1, 0, 0, 0, 0, o); } }

    private void waves(List<Player> ps) {
        for (Iterator<Wave> it = waves.iterator(); it.hasNext(); ) {
            Wave v = it.next(); double old = v.rad; v.rad += .85;
            if (v.rad > 24) { it.remove(); continue; }
            int n = (int) (v.rad * 5); BlockData b = Material.ROOTED_DIRT.createBlockData();
            for (int i = 0; i < n; i++) { double a = i * Math.PI * 2 / n; w.spawnParticle(Particle.BLOCK, v.at.getX() + Math.cos(a) * v.rad, v.at.getY() + .2, v.at.getZ() + Math.sin(a) * v.rad, 3, .1, .25, .1, b); if (i % 3 == 0) w.spawnParticle(Particle.DUST, v.at.getX() + Math.cos(a) * v.rad, v.at.getY() + .2, v.at.getZ() + Math.sin(a) * v.rad, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(0x7dff4a), 1.5f)); }
            if (now % 6 == 0) w.playSound(v.at, Sound.BLOCK_ROOTED_DIRT_BREAK, 2f, .5f);
            for (Player p : ps) { double d = Math.hypot(p.getX() - v.at.getX(), p.getZ() - v.at.getZ()); if (d >= old - .4 && d <= v.rad + .4 && p.getY() - v.at.getY() < .35 && v.done.add(p.getUniqueId())) { hurtPlayer(p, 11); push(p, v.at, .5, .7); } }
        }
    }

    // ======================= 3B hareket =======================
    private void pose() {
        if (rig == null) return;
        if (!rig.valid()) { buildRig(); return; }
        if (!rig.riding(body)) { rig.ride(body); if (!rig.riding(body)) return; }
        rig.lift = (float) (body.getY() - rig.any().getY()) + (el == BossLands.Element.FIRTINA ? .35f + (float) Math.sin(now * .07) * .2f : 0);
        rig.yaw(facing);
        int h = now - hurtAt; rig.tint(h < 6 ? Color.fromRGB(0xff4a4a) : rage ? Color.fromRGB(now % 24 < 12 ? 0xff9a8a : 0xffb4a4) : Color.WHITE);
        double sp = Math.min(1, body.getVelocity().setY(0).length() * 12), t = now; walk += .22 + sp * .22;
        double s = Math.sin(walk) * 28 * sp, br = Math.sin(t * .08) * 2, sink = now < RISE ? -62 * (1 - now / (double) RISE) : 0; int k = now - actAt;
        double up = k < 0 || k > 44 ? 0 : k < 18 ? Math.sin(k / 18.0 * Math.PI / 2) : k < 26 ? 1 : k < 29 ? 1 - (k - 26) / 3.0 * 1.35 : -.35 * (1 - (k - 29) / 15.0); // kaldir, bekle, indir
        double sw = k < 0 || k > 30 ? 0 : k < 12 ? -k / 12.0 : k < 18 ? -1 + (k - 12) / 3.0 : 1 - (k - 18) / 12.0;
        boolean ez = act.equals("ez"), roar = act.equals("kukreme") && k < 40, sav = act.equals("savur"), at = act.equals("at") && k < 34, cek = act.equals("cek") && k < 48;
        double U = ez ? up : 0, W = sav ? sw : 0, sh = roar ? Math.sin(t * 1.4) * 2 : 0;
        boolean fly = el == BossLands.Element.FIRTINA;
        rig.pose(n -> switch (n) {
            case "govde" -> Rig.rot(U * 14 + (roar ? 10 : 0) + br * .6, W * 24, Math.sin(walk) * 3 * sp + sh * .5, 0, sink + Math.abs(Math.sin(walk)) * sp, 0);
            case "kafa" -> Rig.rot((roar ? 20 : br) + U * 10, W * 24 + sh, sh, 0, sink + Math.abs(Math.sin(walk)) * sp, U > 0 ? U * 3 : U * -4);
            case "cene" -> Rig.rot((roar ? -26 : -3 - br) + (at ? -10 : 0), W * 24, sh, 0, sink, 0);
            case "kolsag" -> Rig.rot(ez ? U * 150 : roar ? 24 : cek ? 80 : at ? 110 - Math.abs(k - 14) * 6 : s + br, W * 95, roar ? 40 : cek ? 24 : 4 + W * 10, 0, sink + (fly ? Math.sin(t * .1) * 1.5 : 0), 0);
            case "kolsol" -> Rig.rot(ez ? U * 150 : roar ? 24 : cek ? 80 : -s + br, W * 40, roar ? -40 : cek ? -24 : -4, 0, sink + (fly ? Math.sin(t * .1 + 1) * 1.5 : 0), 0);
            case "bacaksag" -> Rig.rot(-s, 0, 0, 0, sink, 0);
            case "bacaksol" -> Rig.rot(s, 0, 0, 0, sink, 0);
            case "kanatsag" -> Rig.rot(0, Math.sin(t * .12) * 14 + (roar ? 18 : 0), 0, 0, sink, 0);
            case "kanatsol" -> Rig.rot(0, -Math.sin(t * .12) * 14 - (roar ? 18 : 0), 0, 0, sink, 0);
            case "halka1" -> Rig.rot(0, t * 5 % 360, 0, Math.sin(t * .15), sink, 0);
            case "halka2" -> Rig.rot(0, -t * 7 % 360, 0, Math.cos(t * .15), sink, 0);
            case "halka3" -> Rig.rot(0, t * 10 % 360, 0, 0, sink, Math.sin(t * .15) * 1.5);
            default -> Rig.Pose.ZERO;
        }, 3);
        if (el == BossLands.Element.ATES && now % 6 == 0 && now > RISE) w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, body.getLocation().add(0, 5.6, 0), 0, 0, .05, 0, 1);
        if (fly && now % 4 == 0) w.spawnParticle(Particle.CLOUD, body.getLocation().add(0, .3, 0), 4, .7, .1, .7, .02);
        if (el == BossLands.Element.BUZ && now % 4 == 0) w.spawnParticle(Particle.SNOWFLAKE, body.getLocation().add(0, 2.5, 0), 4, 1.3, 1.6, 1.3, .01);
        if (el == BossLands.Element.TOPRAK && now % 6 == 0) w.spawnParticle(Particle.HAPPY_VILLAGER, body.getLocation().add(0, 3, 0), 3, 1.4, 1.8, 1.4, 0);
    }
}
