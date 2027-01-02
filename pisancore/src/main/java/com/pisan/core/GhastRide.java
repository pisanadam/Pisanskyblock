package com.pisan.core;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.lang.reflect.Field;
import java.util.*;

/**
 * Hizli Mutlu Ghast sahibine baglidir: yalniz sahibi ve sahibinin krali surer, ayni krallikta olanlar yolcu olarak biner, baskasi binemez.
 * Oyunda en ondeki oyuncu surer; yetkili yoksa on koltuga gorunmez bir nesne oturur, ghast da yerinde bekler.
 */
final class GhastRide implements Listener {
    private final PisanCore plugin;
    private final NamespacedKey owner, seat;
    private final Set<UUID> queued = new HashSet<>();

    GhastRide(PisanCore plugin) { this.plugin = plugin; owner = new NamespacedKey(plugin, "pisan_ghast_sahip"); seat = new NamespacedKey(plugin, "pisan_ghast_koltuk"); }

    void start() { Bukkit.getScheduler().runTaskTimer(plugin, () -> { for (Player p : Bukkit.getOnlinePlayers()) if (is(p.getVehicle())) arrange((Mob) p.getVehicle()); }, 20L, 20L); }

    void tame(LivingEntity g, Player p) { g.getPersistentDataContainer().set(owner, PersistentDataType.STRING, p.getUniqueId().toString()); }

    private UUID owner(Entity g) { String s = g == null ? null : g.getPersistentDataContainer().get(owner, PersistentDataType.STRING); return s == null ? null : UUID.fromString(s); }
    boolean is(Entity e) { return e instanceof Mob && owner(e) != null; }

    /** Surebilir mi: sahibi ya da sahibinin krali. */
    boolean drives(Player p, Entity g) {
        UUID o = owner(g);
        if (o == null || p.getUniqueId().equals(o)) return o != null;
        KingdomManager.Kingdom k = plugin.kingdoms() == null ? null : plugin.kingdoms().of(o);
        return k != null && p.getUniqueId().equals(k.king);
    }

    /** Binebilir mi: sahibi ya da onunla ayni krallikta olan. */
    boolean rides(Player p, Entity g) {
        if (drives(p, g)) return true;
        KingdomManager.Kingdom k = plugin.kingdoms() == null ? null : plugin.kingdoms().of(owner(g));
        return k != null && k.equals(plugin.kingdoms().of(p.getUniqueId()));
    }

    // ======================= koltuklar =======================
    private void later(Entity g) {
        if (queued.add(g.getUniqueId())) Bukkit.getScheduler().runTask(plugin, () -> { queued.remove(g.getUniqueId()); if (g.isValid()) arrange((Mob) g); });
    }
    private boolean dummy(Entity e) { return e.getPersistentDataContainer().has(seat, PersistentDataType.BYTE); }

    void arrange(Mob g) {
        List<Entity> now = g.getPassengers(), want = new ArrayList<>(); Player driver = null; Entity empty = null;
        for (Entity e : now) { if (dummy(e)) empty = e; else { want.add(e); if (driver == null && e instanceof Player p && drives(p, g)) driver = p; } }
        boolean riders = want.stream().anyMatch(Player.class::isInstance);
        if (driver != null) { want.remove(driver); want.addFirst(driver); }
        if (driver != null || !riders) { if (empty != null) empty.remove(); }
        else {
            if (empty == null) {
                empty = g.getWorld().spawn(g.getLocation(), ItemDisplay.class, d -> { d.setPersistent(false); d.getPersistentDataContainer().set(seat, PersistentDataType.BYTE, (byte) 1); });
                if (!g.addPassenger(empty)) { empty.remove(); ((Player) want.stream().filter(Player.class::isInstance).findFirst().get()).leaveVehicle(); return; }
            }
            want.addFirst(empty);
        }
        if (!g.getPassengers().equals(want)) order(g, want);
        boolean aware = driver != null || !riders; // surucusuz yolcu varken gezinmez, oldugu yerde durur
        if (g.isAware() != aware) g.setAware(aware);
    }

    private static Field list;
    /** Bukkit'te yolcu sirasini degistirmenin yolu yok; liste dogrudan yazilir, oyunculara degisikligi sunucu bildirir. */
    private void order(Entity g, List<Entity> want) {
        try {
            Object h = g.getClass().getMethod("getHandle").invoke(g);
            if (list == null) for (Class<?> c = h.getClass(); c != null && list == null; c = c.getSuperclass()) try { Field f = c.getDeclaredField("passengers"); f.setAccessible(true); list = f; } catch (NoSuchFieldException ignored) { }
            List<?> cur = (List<?>) list.get(h); List<Object> out = new ArrayList<>();
            for (Entity e : want) { Object x = e.getClass().getMethod("getHandle").invoke(e); if (cur.contains(x)) out.add(x); }
            if (out.size() == cur.size()) list.set(h, com.google.common.collect.ImmutableList.copyOf(out));
        } catch (ReflectiveOperationException | RuntimeException ex) { plugin.getLogger().warning("Ghast koltugu siralanamadi: " + ex); }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBoard(EntityMountEvent e) {
        if (!(e.getEntity() instanceof Player p) || !is(e.getMount()) || rides(p, e.getMount())) return;
        e.setCancelled(true);
        p.sendActionBar(PisanCore.color("&cBu ghasta sadece &f" + plugin.store().name(owner(e.getMount())) + " &cve krallığındakiler binebilir."));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMount(EntityMountEvent e) {
        if (!(e.getEntity() instanceof Player p) || !is(e.getMount())) return;
        later(e.getMount());
        if (!drives(p, e.getMount())) p.sendActionBar(PisanCore.color("&dYolcusun. &7Ghastı sadece sahibi &f" + plugin.store().name(owner(e.getMount())) + " &7ve kralı sürebilir."));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent e) { if (e.getEntity() instanceof Player && is(e.getDismounted())) later(e.getDismounted()); }

    // ======================= sahiplik =======================
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onUse(PlayerInteractEntityEvent e) {
        Entity g = e.getRightClicked(); if (!is(g)) return;
        Player p = e.getPlayer(); Material m = p.getInventory().getItem(e.getHand()).getType();
        if (e.getHand() == org.bukkit.inventory.EquipmentSlot.HAND && m.isAir() && p.isSneaking() && p.getUniqueId().equals(owner(g))) { e.setCancelled(true); plugin.gear().pocket(p, (LivingEntity) g); return; }
        if (!drives(p, g)) { if (m == Material.SHEARS || m == Material.LEAD || m == Material.NAME_TAG) { e.setCancelled(true); mine(p, g); } }
        else if (g.getPassengers().size() >= 4) for (Entity x : g.getPassengers()) if (dummy(x)) x.remove(); // on koltuk surucuye acilir
    }
    private void mine(Player p, Entity g) { p.sendActionBar(PisanCore.color("&cBu ghast &f" + plugin.store().name(owner(g)) + " &coyuncusunun.")); }
    @EventHandler(ignoreCancelled = true)
    public void onLeash(PlayerLeashEntityEvent e) { if (is(e.getEntity()) && !drives(e.getPlayer(), e.getEntity())) { e.setCancelled(true); mine(e.getPlayer(), e.getEntity()); } }

    /** Oyuncular vuramaz; yalniz krallik savasinda dusmaninki dusurulebilir. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent e) {
        if (!is(e.getEntity()) || !(e.getDamageSource().getCausingEntity() instanceof Player p)) return;
        KingdomManager km = plugin.kingdoms(); UUID o = owner(e.getEntity());
        if (km != null && km.atWar(km.of(p.getUniqueId()), km.of(o))) return;
        e.setCancelled(true); if (!p.getUniqueId().equals(o)) mine(p, e.getEntity());
    }

    /** Oyun, ghastta tek basina cikan oyuncuyla ghasti da kaldirir; giriste lobiye alindigi icin ghast kaybolurdu: once asagi indirilir. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) { if (is(e.getPlayer().getVehicle())) land(e.getPlayer()); }
    /** Sunucu kapanirken (cikis olayi artik gelmez). */
    void stop() { for (Player p : Bukkit.getOnlinePlayers()) if (is(p.getVehicle())) land(p); }

    private void land(Player p) {
        Mob g = (Mob) p.getVehicle(); World w = p.getWorld(); Location at = g.getLocation();
        RayTraceResult r = w.rayTraceBlocks(at, new Vector(0, -1, 0), 400, FluidCollisionMode.ALWAYS, true);
        Location to = r == null || r.getHitBlock() == null || r.getHitBlock().getType() == Material.LAVA ? (plugin.smp().isSmp(w) ? plugin.smp().spawn() : plugin.lobby().skySpawn())
                : new Location(w, at.getX(), r.getHitPosition().getY() + .1, at.getZ(), p.getYaw(), p.getPitch());
        p.leaveVehicle(); p.setFallDistance(0); p.teleport(to);
        if (Bukkit.isStopping() || g.getPassengers().stream().noneMatch(Player.class::isInstance)) { g.setAware(true); for (Entity x : g.getPassengers()) if (dummy(x)) x.remove(); }
    }
}
