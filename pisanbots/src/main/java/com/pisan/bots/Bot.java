package com.pisan.bots;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;

import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Oyundaki bir bot. Beyin kendi is parcaciginda sirali kod gibi yazilir ama sunucuyla ayni anda hic calismaz: ana is parcacigi beyni uyandirir ve
 * bir sonraki istegine kadar bekler. Dunyaya dokunan her sey until()/main() ile ana is parcaciginda yapilir.
 * Refleksler (dovusme, yemek) beyinden once calisir ve o tik beyni bekletir.
 */
final class Bot {

    static final class Quit extends RuntimeException { Quit() { super(null, null, false, false); } }
    /** Isten vazgecildi (yol yok, malzeme yok...). */
    static final class GiveUp extends RuntimeException { final boolean cut; GiveUp(String m) { this(m, false); } GiveUp(String m, boolean cut) { super(m, null, false, false); this.cut = cut; } }
    /** Surmekte olan isi keser (savas cikti, yonetici is verdi). */
    volatile boolean cut, working;

    final PisanBots plugin;
    final Persona who;
    final Memory mem;
    final Body body;
    final Hands hands;
    final Nav nav;
    final Life life;
    final Habits habits;
    final long joined = System.currentTimeMillis();
    long until; // oturum sonu
    volatile String doing = "geldi";

    private final Semaphore toBrain = new Semaphore(0), toMain = new Semaphore(0);
    private volatile Supplier<Object> poll;
    private volatile Object result; private volatile Throwable error;
    private volatile boolean quit, finished;
    private Thread thread;

    Bot(PisanBots plugin, Persona who, Memory mem, Body body) {
        this.plugin = plugin; this.who = who; this.mem = mem; this.body = body;
        hands = new Hands(body); nav = new Nav(body, hands); life = new Life(this); habits = new Habits(this);
        body.turnSpeed = 18 + (who.name.hashCode() & 15);
    }

    void start() {
        poll = () -> Boolean.TRUE;
        thread = Thread.ofPlatform().daemon().name("Bot-" + who.name).unstarted(() -> {
            try {
                toBrain.acquire();
                life.live();
            } catch (Quit | InterruptedException ignored) {
            } catch (Throwable t) { plugin.getLogger().log(java.util.logging.Level.WARNING, who.name + " beyni durdu (" + doing + ")", t); }
            finished = true;
            toMain.release();
        });
        thread.start();
    }

    boolean dead() { return finished; }
    /** SMP'de ve oynuyor (sohbet edebilir). */
    boolean settled() { return !body.gone() && body.isAlive() && player().getWorld().getName().startsWith("pisan_smp"); }

    // ======================= beyin tarafindan cagrilir =======================
    @SuppressWarnings("unchecked")
    <T> T until(Supplier<T> s) {
        if (Thread.currentThread() != thread) return s.get();
        if (quit) throw new Quit();
        if (cut && working) { cut = false; throw new GiveUp("kesildi", true); }
        error = null;
        poll = (Supplier<Object>) (Supplier<?>) s;
        toMain.release();
        try { toBrain.acquire(); } catch (InterruptedException e) { throw new Quit(); }
        if (quit) throw new Quit();
        Throwable t = error;
        if (t instanceof RuntimeException r) throw r;
        if (t != null) throw new RuntimeException(t);
        return (T) result;
    }
    /** Ana is parcaciginda hemen calistirir. */
    void main(Runnable r) { until(() -> { r.run(); return Boolean.TRUE; }); }
    void sleep(int ticks) { int[] n = {ticks}; if (ticks > 0) until(() -> n[0]-- <= 0 ? Boolean.TRUE : null); }

    // ======================= ana is parcacigi =======================
    private int deadFor;

    void tick() {
        body.begin();
        hands.tick();
        hear();
        if (!body.isAlive()) {
            if (deadFor == 0) { life.died(); deadFor = 1; }
            if (++deadFor > 30 + (who.name.hashCode() & 31)) {
                deadFor = 0;
                body.getBukkitEntity().spigot().respawn(); cut = true; // elindeki isi birak, duruma gore yeniden karar ver
            }
            return;
        }
        deadFor = 0;
        if (body.tickCount % 100 == 0 && working && !doing.equals("savas") && settled() && plugin.realm.war(plugin.realm.of(who.id)) != null) cut = true;
        if (body.tickCount % 20 == 0) watch();
        if (nav.view.level != body.level()) nav.view = new Cells.View(body.level());
        if (reflex()) return;
        if (habits.before()) return;
        step();
        habits.after();
        if (nav.idle() && body.isInWater() && !body.jump) body.tread(); // suda beklerken batmaz
    }

    /** Takilma: is basindayken 40 sn ne yerinden oynadi ne blok kirdi/koydu; ya da 5 dk'dir ayni birkac blokta neredeyse hic is cikarmadi. */
    volatile boolean stuck;
    private net.minecraft.world.phys.Vec3 near = Vec3.ZERO, wide = Vec3.ZERO; private int nearT, wideT, nearW, wideW;
    private void watch() {
        Vec3 p = body.position(); int w = hands.work;
        boolean still = !working || life.still || foe != null || body.isUsingItem() || body.isSleeping() || doing.equals("savas") || !settled();
        if (still || p.distanceToSqr(near) > 9 || w - nearW > 1) { near = p; nearT = 0; nearW = w; } else nearT++;
        if (still || p.distanceToSqr(wide) > 100 || w - wideW > 25) { wide = p; wideT = 0; wideW = w; } else wideT++;
        if (nearT < 40 && wideT < 300) return;
        plugin.debug(this, "takildi: " + doing + " " + body.blockPosition().toShortString() + " " + nav.debug());
        nearT = wideT = 0; stuck = true; cut = true;
    }

    private void step() {
        for (int i = 0; i < 400; i++) {
            Supplier<Object> s = poll;
            if (finished || s == null) return;
            Object r = null; Throwable t = null;
            try { r = s.get(); } catch (Throwable x) { t = x; }
            if (r == null && t == null) return;
            result = r; error = t; poll = null;
            if (!wake(3000)) return;
        }
    }

    private boolean wake(long ms) {
        toBrain.release();
        try {
            if (toMain.tryAcquire(ms, TimeUnit.MILLISECONDS)) return true;
        } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        plugin.getLogger().warning(who.name + " beyni cevap vermiyor (" + doing + "), kapatiliyor: " + Arrays.toString(thread.getStackTrace()).replace(',', '\n'));
        finished = true; quit = true; thread.interrupt();
        return false;
    }

    /** Beyni kapatir (ana is parcaciginda). */
    void close() {
        if (!finished) { quit = true; poll = null; toBrain.release(); try { toMain.tryAcquire(1000, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) { } }
        mem.lastSeen = System.currentTimeMillis();
        mem.played += (System.currentTimeMillis() - joined) / 1000;
        mem.save();
    }

    private void hear() {
        String s;
        while ((s = body.link.lines.poll()) != null) try { life.saw(s); } catch (RuntimeException e) { plugin.getLogger().warning(who.name + " satir: " + e); }
    }

    // ======================= refleksler =======================
    LivingEntity foe; private int foeFor, blocked; private double foeDist; private final Map<Integer, Integer> ignore = new HashMap<>();
    private boolean fighting, eating, surfacing;
    private int strafe = 1, healFor;
    /** Bu oyuncu dusman mi (savas ya da kendini savunma). */
    final Map<UUID, Long> angry = new HashMap<>();

    double hp() { return body.getHealth() / body.getMaxHealth(); }

    private boolean reflex() {
        int now = body.tickCount;
        // yemek
        boolean near = foe != null && foe.distanceTo(body) < 7;
        boolean guard = body.isUsingItem() && body.getUsedItemHand() == net.minecraft.world.InteractionHand.OFF_HAND;
        if (guard) { if (foe == null || !foe.isAlive()) body.stopUsingItem(); }
        else if (body.isUsingItem()) { if (near && hp() > 0.5 && !eating) body.stopUsingItem(); else return true; }
        eating = false;
        int food = body.getFoodData().getFoodLevel();
        if (!near && !body.isInWater() && (food <= 14 || food < 20 && hp() < 0.65) && now % 10 == 0 && hands.eat()) { eating = true; nav.hands.stop(); return true; }

        // bogulma: suda nefes azaldiysa yukari; kum/cakil altinda kaldiysa kendini kazip cikarir
        if (body.isUnderWater() && body.getAirSupply() < 110) surfacing = true;
        if (surfacing) {
            if (!body.isUnderWater()) { if (body.getAirSupply() > 200) surfacing = false; if (surfacing && body.isInWater()) { body.jump = true; return true; } }
            else { body.jump = true; BlockPos up = BlockPos.containing(body.getEyePosition()).above(); if ((nav.view.cell(up) & (Cells.PASS | Cells.WATER)) == 0) hands.dig(up); return true; }
        }
        if (body.isInWall()) { hands.dig(BlockPos.containing(body.getEyePosition())); return true; }

        if (now % 6 == 0) scan();
        if (foe == null) {
            fighting = false;
            // cani azken ise devam etmez, biraz toparlanir
            if (hp() < 0.45 && food > 17 && !body.isInWater() && !body.isOnFire() && body.getLastHurtByMobTimestamp() < now - 60 && healFor < 400) { healFor++; nav.hands.stop(); return true; }
            if (hp() > 0.7) healFor = 0;
            return false;
        }
        if (!foe.isAlive() || foe.level() != body.level() || foe.distanceTo(body) > (foe instanceof Player ? 24 : 14)) {
            if (!foe.isAlive() && foe.getLastHurtByMob() == body) { mem.add(foe instanceof Player ? "oyuncu" : "yaratik", 1); if (foe instanceof Player p) { mem.event("oldurdu", p.getScoreboardName()); mem.bond(p.getScoreboardName(), -2); } }
            foe = null; fighting = false; return false;
        }
        return fight();
    }

    private void scan() {
        if (foe != null && foe.isAlive() && foe instanceof Player && foe.distanceTo(body) < 20) return;
        ignore.values().removeIf(t -> t < body.tickCount);
        LivingEntity hit = body.getLastHurtByMob();
        LivingEntity best = null; double bd = 1e9;
        for (Entity e : body.level().getEntities(body, body.getBoundingBox().inflate(foe instanceof Player ? 20 : 12, 5, foe instanceof Player ? 20 : 12))) {
            if (!(e instanceof LivingEntity l) || !l.isAlive() || ignore.containsKey(l.getId())) continue;
            double d = l.distanceTo(body);
            boolean bad;
            if (l instanceof Player p) {
                if (p.isCreative() || p.isSpectator() || !life.enemy(p)) continue;
                bad = true;
            } else if (l.getType() == net.minecraft.world.entity.EntityTypes.ENDERMAN) bad = l == hit;
            else bad = l instanceof Enemy && (d < 8.5 || l == hit);
            if (bad && body.isInWater() && l instanceof net.minecraft.world.entity.monster.zombie.Drowned && d > 3) continue; // suda bogulanla ugrasmaz, yuzup gider
            if (!bad || !body.hasLineOfSight(l)) continue;
            if (l != hit && !noticed(l, d)) continue;
            if (l != hit && d > 5 && (l instanceof net.minecraft.world.entity.monster.RangedAttackMob || l instanceof Creeper) && body.getArmorValue() < 8) continue; // zirhsizken bulasmaz
            if (d < bd) { bd = d; best = l; }
        }
        if (best != foe) { foe = best; foeFor = 0; blocked = 0; foeDist = 1e9; }
    }

    private final Map<Integer, Integer> seen = new HashMap<>();
    /** Insan tepkisi: arkasindakini ancak dibine gelince (ya da fitili yaninca) duyar, gordugune de hemen degil biraz sonra doner. */
    private boolean noticed(LivingEntity l, double d) {
        int now = body.tickCount; Integer t = seen.get(l.getId());
        if (t != null && now - t > 200) t = null;
        if (t == null) {
            Vec3 to = l.position().subtract(body.position()).normalize(); boolean behind = to.dot(Vec3.directionFromRotation(0, body.getYRot())) < -0.2;
            if (behind && d > (l instanceof Creeper c && c.getSwellDir() <= 0 ? 2.5 : 4.5)) return false;
            if (seen.size() > 60) seen.values().removeIf(x -> now - x > 200);
            seen.put(l.getId(), t = now + (int) ((1 - who.skill) * 14) + body.getRandom().nextInt(7));
        }
        return now >= t;
    }

    /** Kalkan: iskelet yayini gererken ve creeper patlarken kalkani kaldirip ona doner; ok gecince indirir. */
    private boolean shield(double d) {
        boolean has = body.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD) && !body.getCooldowns().isOnCooldown(body.getOffhandItem());
        boolean draw = foe instanceof net.minecraft.world.entity.monster.RangedAttackMob && d > 2.2 && (foe.isUsingItem() && foe.getTicksUsingItem() > 7 || arrow());
        boolean boom = foe instanceof Creeper c && d < 6 && (c.getSwellDir() > 0 || c.isIgnited());
        boolean up = body.isUsingItem() && body.getUsedItemHand() == net.minecraft.world.InteractionHand.OFF_HAND;
        if (!has || !draw && !boom) { if (up) body.stopUsingItem(); return false; }
        body.look(foe.getEyePosition());
        if (!up) { nav.hands.stop(); body.gameMode.useItem(body, body.level(), body.getOffhandItem(), net.minecraft.world.InteractionHand.OFF_HAND); }
        double dx = body.getX() - foe.getX(), dz = body.getZ() - foe.getZ(), h = Math.max(0.01, Math.sqrt(dx * dx + dz * dz)); int k = boom ? 1 : -1;
        Vec3 a = flat(dx / h * k, dz / h * k); if (a != null) { body.goX = a.x; body.goZ = a.z; } // creeperdan geri, iskelete dogru
        if (boom && d > 5) { body.stopUsingItem(); return false; }
        return true;
    }
    /** Bana dogru gelen ok var mi. */
    private boolean arrow() {
        for (Entity e : body.level().getEntities(body, body.getBoundingBox().inflate(9), x -> x instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow))
            if (e.getDeltaMovement().lengthSqr() > 0.25 && e.getDeltaMovement().dot(body.position().subtract(e.position())) > 0) return true;
        return false;
    }

    private boolean fight() {
        double d = foe.distanceTo(body);
        boolean armed = Hands.swordRank(best()) >= 4;
        boolean pvp = foe instanceof Player;
        boolean flee = !pvp ? (hp() < 0.35 || !armed && hp() < 0.55 && !who.brave) : hp() < 0.28 && !who.brave;
        if (foe instanceof Creeper c && c.getSwellDir() > 0 && d < 5) flee = true;
        if (hp() < 0.45 && hands.apple()) { eating = true; fighting = false; return true; }
        if (!pvp && shield(d)) return true;
        if (!fighting) { fighting = true; nav.hands.stop(); hands.weapon(); strafe = ThreadLocalRandom.current().nextBoolean() ? 1 : -1; }
        foeFor++;
        if (foeFor > 20 * (pvp ? 90 : 18)) { ignore.put(foe.getId(), body.tickCount + 300); foe = null; return false; }
        double dx = foe.getX() - body.getX(), dz = foe.getZ() - body.getZ(), h = Math.max(0.01, Math.sqrt(dx * dx + dz * dz)), dy = foe.getY() - body.getY();
        if (flee) {
            Vec3 a = flat(-dx / h, -dz / h);
            if (a == null) a = flat(-dz / h, dx / h);
            if (a == null) a = flat(dz / h, -dx / h);
            if (a != null) { body.goX = a.x; body.goZ = a.z; body.sprint = true; body.look(body.getEyePosition().add(a.x * 4, 0, a.z * 4)); climb(); }
            else if (hands.charged() && d < 3) { body.look(foe.getEyePosition()); hands.hit(foe); }
            if (d > 9 && hp() < 0.7) { int f = body.getFoodData().getFoodLevel(); if (f < 20) hands.eat(); }
            return true;
        }
        body.look(new Vec3(foe.getX(), foe.getY() + foe.getBbHeight() * 0.75, foe.getZ()));
        boolean reach = body.isWithinEntityInteractionRange(foe.getBoundingBox(), 0) && body.hasLineOfSight(foe);
        if (d > 2.3) {
            Vec3 a = flat(dx / h, dz / h);
            if (a == null && d > 3) {
                if (++blocked > 25) { ignore.put(foe.getId(), body.tickCount + 200); foe = null; fighting = false; return false; }
            } else if (a != null) { body.goX = a.x; body.goZ = a.z; body.sprint = d > 3.5; climb(); }
            if (d < foeDist - 0.2) { foeDist = d; blocked = 0; } else if (++blocked > 120 && !reach) { ignore.put(foe.getId(), body.tickCount + 200); foe = null; fighting = false; return false; }
        } else if (foe instanceof Creeper && !hands.charged()) { Vec3 a = flat(-dx / h, -dz / h); if (a != null) { body.goX = a.x; body.goZ = a.z; } } // vur, geri cekil
        else if (d < 1.6) { body.goX = -dx / h * 0.6; body.goZ = -dz / h * 0.6; }
        else if (pvp || body.tickCount % 40 < 20) { if (body.tickCount % 23 == 0) strafe = -strafe; Vec3 a = flat(-dz / h * strafe, dx / h * strafe); if (a != null) { body.goX = a.x * 0.8; body.goZ = a.z * 0.8; } }
        if (body.isInWater()) body.tread();
        if (reach && hands.charged() && body.facing(30)) {
            if (pvp && body.onGround() && who.skill > 0.6 && body.getRandom().nextInt(4) == 0) body.jump = true; // kritik denemesi
            if (body.getRandom().nextDouble() < (1 - who.skill) * 0.22) hands.miss(); else hands.hit(foe);
        }
        return Math.abs(dy) < 6;
    }

    private void climb() { if (body.onGround() && body.horizontalCollision) body.jump = true; }

    /** Bu yonde bir adim guvenli mi (ucurum, lav, duvar degil). */
    private Vec3 flat(double ux, double uz) {
        for (double k = 0.7; k < 1.7; k += 0.8) {
            int x = net.minecraft.util.Mth.floor(body.getX() + ux * k), z = net.minecraft.util.Mth.floor(body.getZ() + uz * k), y = net.minecraft.util.Mth.floor(body.getY() + 0.1);
            boolean ok = false;
            for (int dy = 1; dy >= -3; dy--) {
                int f = nav.view.cell(x, y + dy, z), g = nav.view.cell(x, y + dy - 1, z), head = nav.view.cell(x, y + dy + 1, z);
                if ((f & (Cells.LAVA | Cells.BAD)) != 0) return null;
                if ((f & (Cells.PASS | Cells.WATER | Cells.HALF)) != 0 && (head & (Cells.PASS | Cells.WATER)) != 0 && ((g & Cells.FLOOR) != 0 || (f & (Cells.WATER | Cells.HALF)) != 0)) { ok = true; break; }
            }
            if (!ok) return null;
        }
        return new Vec3(ux, 0, uz);
    }

    private org.bukkit.Material best() {
        org.bukkit.Material m = org.bukkit.Material.AIR;
        for (int i = 0; i < 36; i++) { var it = hands.inv().getItem(i); if (it != null && Hands.swordRank(it.getType()) > Hands.swordRank(m)) m = it.getType(); }
        return m;
    }

    ServerLevel level() { return body.level(); }
    BlockPos at() { return body.blockPosition(); }
    String name() { return who.name; }
    org.bukkit.entity.Player player() { return body.getBukkitEntity(); }
}
