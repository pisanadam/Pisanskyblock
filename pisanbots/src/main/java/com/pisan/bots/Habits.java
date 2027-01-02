package com.pisan.bots;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Isle ilgisi olmayan insan halleri: yazarken durur, arada dalar, yanindan gecene bakar, egilip selam verir, kendisine bakilinca doner.
 * before() dogru donerse o tik beyin bekler (yapilan is bozulmaz, yalniz gecikir); after() beynin verdigi bakisin ustune yazar.
 */
final class Habits {
    private final Bot b; private final Body me; private final Random rnd = new Random();
    /** Ne kadar agirdan alir (0 telasli, 1 rahat). */
    private final double calm;
    private final Deque<int[]> typing = new ArrayDeque<>();
    private int hold, pause, crouch, glance, flips, flipAt, stare, answeredAt = -9999, stareAt = -9999, askedAt = -99999;
    private ServerPlayer guest, near; private boolean nearSneak;
    private final Map<UUID, Integer> met = new HashMap<>();
    /** Kac kez ne yapti (yonetici dokumu icin). */
    final Map<String, Integer> log = new TreeMap<>();

    Habits(Bot b) {
        this.b = b; me = b.body; int h = b.who.name.hashCode() >>> 4; calm = (h & 15) / 15.0;
        pause = 300 + rnd.nextInt(600);
        b.nav.hop = (h >>> 4 & 7) / 9.0;
    }
    private void note(String k) { log.merge(k, 1, Integer::sum); }

    /** Sohbet: from..to tikleri arasinda klavyede. */
    void types(int wait, int dur) { int t = me.tickCount + Math.max(0, wait); typing.addLast(new int[]{t, t + dur}); note("yazdi"); }

    private boolean free() { return me.onGround() && !me.isInWater() && !me.onClimbable() && !me.isUsingItem() && !b.hands.busy() && !me.isSleeping() && b.angry.isEmpty() && !b.doing.equals("savas"); }

    boolean before() {
        int now = me.tickCount;
        while (!typing.isEmpty() && typing.peekFirst()[1] <= now) typing.pollFirst();
        people(now);
        if (!free()) { hold = crouch = 0; return false; }
        if (!typing.isEmpty() && typing.peekFirst()[0] <= now) return true; // elleri klavyede
        if (crouch > 0) { crouch--; me.sneak = crouch / 4 % 2 == 1; if (guest != null) me.look(guest.getEyePosition()); return true; }
        if (hold > 0) { hold--; if (guest != null && glance > 0) { glance--; me.look(guest.getEyePosition()); } return true; }
        if (b.life.still || !b.working) return false;
        if (--pause > 0) return false;
        // kisa dalma: cantaya bakar, dusunur
        pause = (int) ((500 + rnd.nextInt(1500)) * (1.4 - 0.8 * calm)); hold = 10 + rnd.nextInt(20 + (int) (50 * calm)); note("durakladi");
        if (rnd.nextInt(3) == 0) me.look(me.getYRot() + rnd.nextInt(140) - 70, rnd.nextInt(30) - 8);
        return true;
    }

    void after() {
        if (glance <= 0) return;
        glance--;
        boolean can = !b.hands.busy() && !me.isUsingItem() && !me.isSwimming() && !me.onClimbable() && (!b.nav.idle() || b.life.still);
        if (!can || guest == null || guest.isRemoved() || guest.distanceTo(me) > 14) { glance = 0; return; }
        if (me.onGround()) me.look(guest.getEyePosition());
    }

    private void people(int now) {
        if (near != null) { // eglence: karsindaki cok egilip kalkiyorsa ayni sekilde cevap verir
            boolean s = near.isShiftKeyDown(); if (now - flipAt > 30) flips = 0;
            if (s != nearSneak) { nearSneak = s; flips++; flipAt = now; }
            if (flips >= 4 && now - answeredAt > 160 && free()) { answeredAt = now; flips = 0; guest = near; crouch = 4 * (4 + 2 * rnd.nextInt(3)); note("egildi"); }
        }
        if (now % 10 != b.body.getId() % 10) return;
        ServerPlayer best = null; double bd = 9;
        for (ServerPlayer p : me.level().players()) {
            if (p == me || p.isSpectator() || p.isInvisible() || !p.isAlive()) continue;
            double d = p.distanceTo(me) + (p instanceof Body ? 2 : 0); if (d < bd && me.hasLineOfSight(p)) { bd = d; best = p; }
        }
        boolean real = best != null && !(best instanceof Body);
        if (best != near) { near = real ? best : null; flips = 0; stare = 0; if (near != null) nearSneak = near.isShiftKeyDown(); }
        if (best == null || b.life.enemy(best)) return;
        String name = best.getScoreboardName(); int bond = b.mem.bond(name);
        Integer last = met.get(best.getUUID());
        if (last == null || now - last > 12000) {
            met.put(best.getUUID(), now); double k = real ? 0.85 : bond > 2 ? 0.55 : 0.25;
            if (rnd.nextDouble() < k) { guest = best; glance = 30 + rnd.nextInt(40); note("selamladi"); if (bd < 7.5 && rnd.nextInt(3) > 0 && free()) { hold = 12; crouch = 4 * (2 + 2 * rnd.nextInt(2)); } }
        } else if (glance <= 0 && rnd.nextInt(real ? 12 : 30) == 0) { guest = best; glance = 12 + rnd.nextInt(25); note("bakti"); }
        // biri durup gozunun icine bakiyorsa isini birakip ona doner
        if (real && bd < 5) {
            Vec3 d = me.getEyePosition().subtract(best.getEyePosition()).normalize();
            stare = best.getLookAngle().dot(d) > 0.96 && best.getKnownSpeed().horizontalDistanceSqr() < 0.01 ? stare + 1 : 0;
            if (stare >= 5 && now - stareAt > 500 && free()) {
                stareAt = now; stare = 0; guest = best; glance = hold = 50 + rnd.nextInt(50); note("dondu");
                if (now - askedAt > 12000 && rnd.nextInt(3) > 0) { askedAt = now; b.plugin.talk.near(b, best.getBukkitEntity()); }
            }
        }
    }
}
