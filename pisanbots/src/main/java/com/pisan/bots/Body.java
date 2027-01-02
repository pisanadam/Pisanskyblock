package com.pisan.bots;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.UUID;

/**
 * Botun dunyadaki govdesi: sunucunun kendi oyuncu sinifi. Aclik, hasar, esya, kirma suresi, olum hep normal oyuncu kurallariyla isler;
 * tek fark hareketi istemci yerine sunucunun hesaplamasi.
 */
final class Body extends ServerPlayer {

    private static final Field LATENCY, AWAIT;
    static {
        try {
            AWAIT = net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredField("awaitingPositionFromClient"); AWAIT.setAccessible(true);
            LATENCY = ServerCommonPacketListenerImpl.class.getDeclaredField("latency"); LATENCY.setAccessible(true); }
        catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
    }

    static final int VIEW = 4;

    final Link link;
    // istenen hareket (dunya yonunde), her tik yeniden verilir
    double goX, goZ;
    boolean jump, sneak, sprint, dive;
    private float wantYaw, wantPitch;
    private boolean turning;
    private float overYaw, overPitch; // hizli donuste hedefi biraz kacirip duzeltir
    float turnSpeed = 28;

    private Body(MinecraftServer server, ServerLevel level, GameProfile profile, ClientInformation info, Link link) {
        super(server, level, profile, info);
        this.link = link;
    }

    /** Botu sunucuya oyuncu olarak sokar (kayitli esyasi, yeri ve cani varsa onlarla). */
    static Body join(GameProfile profile, HumanoidArm arm, int ping) {
        MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
        var list = server.getPlayerList();
        ClientInformation info = new ClientInformation("tr_tr", VIEW, ChatVisiblity.FULL, true, 0x7F, arm, false, true, ParticleStatus.MINIMAL);
        Optional<CompoundTag> tag = list.loadPlayerData(new NameAndId(profile));
        World w = null;
        Location at = null;
        ValueInput in = null;
        if (tag.isPresent()) {
            in = TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), tag.get());
            var a = in.getLong("WorldUUIDMost"); var b = in.getLong("WorldUUIDLeast");
            if (a.isPresent() && b.isPresent()) w = Bukkit.getWorld(new UUID(a.get(), b.get()));
            var saved = in.read(ServerPlayer.SavedPosition.MAP_CODEC).orElse(ServerPlayer.SavedPosition.EMPTY);
            if (w != null && saved.position().isPresent()) {
                Vec3 v = saved.position().get();
                at = new Location(w, v.x, v.y, v.z, saved.rotation().map(r -> r.x).orElse(0f), 0);
            }
        }
        if (at == null) at = Bukkit.getWorlds().get(0).getSpawnLocation().add(0.5, 0, 0.5);
        ServerLevel level = ((CraftWorld) at.getWorld()).getHandle();
        Link link = new Link();
        Body body = new Body(server, level, profile, info, link);
        link.self = body.getId();
        if (in != null) body.load(in);
        body.snapTo(at.getX(), at.getY(), at.getZ(), at.getYaw(), 0);
        list.placeNewPlayer(link, body, CommonListenerCookie.createInitial(profile, false));
        body.getBukkitEntity().setViewDistance(VIEW);
        body.getBukkitEntity().setSendViewDistance(2);
        body.getBukkitEntity().setSimulationDistance(3);
        body.getBukkitEntity().setSleepingIgnored(true); // gercek oyuncular uyuyunca gece gecsin
        try { LATENCY.setInt(body.connection, ping); } catch (IllegalAccessException ignored) { }
        body.wantYaw = body.getYRot();
        return body;
    }

    void leave() { link.leave(); }

    boolean gone() { return !link.isConnected() || hasDisconnected(); }

    @Override public boolean isClientAuthoritative() { return false; }

    // ======================= her tik =======================
    /** Beyin calismadan once: onceki tikin isteklerini sifirlar. */
    void begin() {
        settle();
        goX = goZ = 0; jump = false; sprint = false; sneak = false; dive = false;
    }

    @Override public void tick() {
        if (gone()) { super.tick(); return; }
        if (isShiftKeyDown() != sneak) setShiftKeyDown(sneak);
        turn();
        steer();
        if (tickCount % 10 == 0) { connection.resetPosition(); level().getChunkSource().move(this); }
        super.tick();
        double x = getX(), y = getY(), z = getZ();
        doTick();
        double dx = getX() - x, dy = getY() - y, dz = getZ() - z;
        if (dx * dx + dy * dy + dz * dz < 4) checkMovementStatistics(dx, dy, dz); // yurume aclik yakar
    }

    /** Istemcinin yapacagi onaylar: isinlanma kabulu, savrulma. */
    private void settle() {
        int t = link.teleport;
        if (t >= 0) {
            link.teleport = -1;
            if (!connection.hasClientLoaded()) connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
            try { AWAIT.set(connection, null); } catch (IllegalAccessException ignored) { }
            hasChangedDimension();
            connection.resetPosition();
            setDeltaMovement(Vec3.ZERO);
            link.push = null; link.blast = null;
        }
        Vec3 v = link.push;
        if (v != null) { link.push = null; setDeltaMovement(v); }
        v = link.blast;
        if (v != null) { link.blast = null; setDeltaMovement(getDeltaMovement().add(v)); }
    }

    // ======================= yonelme =======================
    void look(Vec3 at) {
        Vec3 e = getEyePosition();
        double dx = at.x - e.x, dy = at.y - e.y, dz = at.z - e.z, h = Math.sqrt(dx * dx + dz * dz);
        look(h < 1e-4 ? getYRot() : (float) (Mth.atan2(dz, dx) * 180 / Math.PI) - 90, (float) (-(Mth.atan2(dy, h) * 180 / Math.PI)));
    }
    void look(BlockPos p) { look(Vec3.atCenterOf(p)); }
    void look(float yaw, float pitch) {
        float d = Mth.wrapDegrees(yaw - wantYaw);
        if (Math.abs(d) > 35) { overYaw = Mth.clamp((float) getRandom().nextGaussian() * 0.05f * d, -7, 7); overPitch = Mth.clamp((float) getRandom().nextGaussian() * 2, -4, 4); }
        wantYaw = yaw; wantPitch = Mth.clamp(pitch, -90, 90); turning = true; }
    /** Bakis su an istenen yere yeterince donuk mu. */
    boolean facing(float tolerance) { return Math.abs(Mth.wrapDegrees(wantYaw - getYRot())) <= tolerance && Math.abs(wantPitch - getXRot()) <= tolerance; }

    private void turn() {
        if (!turning) return;
        overYaw *= 0.84f; overPitch *= 0.84f;
        float dy = Mth.wrapDegrees(wantYaw + overYaw - getYRot()), dp = Mth.clamp(wantPitch + overPitch, -90, 90) - getXRot();
        float d = (float) Math.sqrt(dy * dy + dp * dp);
        if (d < 0.5f) { turning = false; return; }
        float step = Math.min(d, Math.max(2.5f, Math.min(turnSpeed, d * 0.45f))); // once hizli, yaklasinca yavas: insan eli gibi
        setYRot(getYRot() + dy / d * step);
        setXRot(getXRot() + dp / d * step);
        setYHeadRot(getYRot());
    }

    private void steer() {
        double l = Math.sqrt(goX * goX + goZ * goZ);
        if (l < 1e-6) { xxa = 0; zza = 0; if (isSprinting()) setSprinting(false); }
        else {
            double r = Math.toRadians(getYRot()), nx = goX / l, nz = goZ / l, k = Math.min(1, l);
            double f = nz * Math.cos(r) - nx * Math.sin(r), s = nx * Math.cos(r) + nz * Math.sin(r);
            if (sneak) k *= 0.3;
            zza = (float) (f * k); xxa = (float) (s * k);
            boolean run = sprint && f > 0.7 && !sneak && getFoodData().getFoodLevel() > 6 && !isUsingItem();
            if (run != isSprinting()) setSprinting(run);
        }
        if (isUsingItem()) { xxa *= 0.2f; zza *= 0.2f; }
        setJumping(jump);
        if (dive && isInWater()) setDeltaMovement(getDeltaMovement().add(0, -0.04, 0)); // istemcide suda egilme tusu
    }

    // ======================= yuzme =======================
    /** Bulundugu su sutununun yuzeyi; suda degilse NaN. */
    double surface() {
        BlockPos p = BlockPos.containing(getX(), getY() + 0.1, getZ());
        double top = Double.NaN;
        for (int i = 0; i < 24; i++, p = p.above()) {
            var f = level().getFluidState(p);
            if (!f.is(net.minecraft.tags.FluidTags.WATER)) break;
            top = p.getY() + f.getOwnHeight();
        }
        return top;
    }
    /** Suda dik durma: goguse kadar suda, bas disarida. Surekli ziplamak suyun ustunde yuruyor gibi gosterir. */
    void tread() { double s = surface(); if (s == s && getY() < s - 1.3) jump = true; }
    /** Derin suda yatay yuzme: once dalar, sonra egimle yuzeye yakin kalir. */
    void swim(double x, double z) {
        double s = surface(); if (s != s) return;
        sprint = true;
        if (!isSwimming()) { if (!isUnderWater()) dive = true; return; }
        double want = s - 0.22 + 0.12 * Math.sin(tickCount * 0.07 + getId());
        look((float) (Mth.atan2(z - getZ(), x - getX()) * 180 / Math.PI) - 90, (float) Mth.clamp((getY() - want) * 70, -40, 40));
    }

    /** Gidilecek nokta (yatay). */
    void toward(double x, double z, double k) {
        double dx = x - getX(), dz = z - getZ(), l = Math.sqrt(dx * dx + dz * dz);
        if (l < 1e-3) return;
        goX = dx / l * k; goZ = dz / l * k;
    }
}
