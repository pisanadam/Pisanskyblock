package com.pisan.core;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/**
 * /mobilya: 3B esyalar. Koyulunca yerine gorunmez blok (bariyer) + kalici ItemDisplay gelir; sol tikla sokulup geri alinir.
 * Koyma ve sokme normal blok gibi izin sorar (ada / krallik korumasi). Sandalye, koltuk, tahta sag tikla oturulur; savas topu ates eder.
 */
public final class FurnitureManager implements Listener, CommandExecutor, TabCompleter {

    /** seat: oturma yuksekligi (0 = oturulmaz). royal: yalniz SMP'de krallik uyesine satilir, renk krallik renginden. */
    record Def(String id, String name, Material base, double price, double seat, boolean royal) { String model() { return MODEL_COLOR.contains(id) ? id + "_kirmizi" : id; } }
    private static final Set<String> MODEL_COLOR = Set.of("taht", "sancak");
    private static final Map<String, Def> DEFS = new LinkedHashMap<>();
    private static void def(String id, String name, Material base, double price, double seat, boolean royal) { DEFS.put(id, new Def(id, name, base, price, seat, royal)); }
    static {
        def("sandalye", "&eSandalye", Material.OAK_STAIRS, 1500, .56, false); def("koltuk", "&9Koltuk", Material.BLUE_WOOL, 3000, .52, false); def("masa", "&6Masa", Material.OAK_PLANKS, 2000, 0, false);
        def("lamba", "&eAyaklı Lamba", Material.LANTERN, 2500, 0, false); def("saksi", "&aSaksı Ağacı", Material.FLOWER_POT, 1500, 0, false); def("kitaplik", "&6Kitaplık", Material.BOOKSHELF, 4000, 0, false);
        def("buzdolabi", "&fBuzdolabı", Material.IRON_BLOCK, 5000, 0, false); def("televizyon", "&bTelevizyon", Material.BLACK_CONCRETE, 7500, 0, false); def("heykel", "&7Kral Heykeli", Material.STONE_BRICKS, 10000, 0, false);
        def("sancak", "&cKrallık Sancağı", Material.RED_WOOL, 5000, 0, true); def("taht", "&6&lTaht", Material.RED_WOOL, 25000, .6, true); def("top", "&4&lSavaş Topu", Material.DISPENSER, 30000, 0, true);
    }
    private static final int PER_CHUNK = 40;

    private static final class Menu implements InventoryHolder { Inventory inv; final Map<Integer, String> slots = new HashMap<>(); @Override public Inventory getInventory() { return inv; } }

    private final PisanCore plugin;
    private final NamespacedKey ID, SEAT;
    private final Map<UUID, Long> reload = new HashMap<>(); // top -> tekrar atabilecegi zaman

    public FurnitureManager(PisanCore plugin) { this.plugin = plugin; ID = new NamespacedKey(plugin, "mobilya"); SEAT = new NamespacedKey(plugin, "oturak"); }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private double price(Def d) { return plugin.getConfig().getDouble("mobilya-fiyat." + d.id(), d.price()); }

    ItemStack item(Def d) {
        ItemStack it = new ItemStack(d.base());
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(PisanCore.color("&r" + d.name()));
        List<String> l = new ArrayList<>();
        if (d.id().equals("top")) l.addAll(List.of("&7Sağ tık: ateş et &8(3 barut + 1 demir)", "&7Bloklara zarar vermez."));
        else if (d.seat() > 0) l.add("&7Sağ tık: otur");
        l.add("&7Sol tık: sök ve geri al");
        l.replaceAll(PisanCore::color);
        m.setLore(l);
        m.getPersistentDataContainer().set(ID, PersistentDataType.STRING, d.id());
        PackManager.model(m, d.model());
        it.setItemMeta(m);
        return it;
    }

    private Def of(ItemStack it) { if (it == null || !it.hasItemMeta()) return null; String s = it.getItemMeta().getPersistentDataContainer().get(ID, PersistentDataType.STRING); return s == null ? null : DEFS.get(s); }
    private Def of(Entity e) { String s = e.getPersistentDataContainer().get(ID, PersistentDataType.STRING); return s == null ? null : DEFS.get(s); }

    private ItemDisplay at(Block b) {
        for (ItemDisplay d : b.getWorld().getNearbyEntitiesByType(ItemDisplay.class, b.getLocation().add(.5, 0, .5), .3)) if (d.getLocation().getBlock().equals(b) && of(d) != null) return d;
        return null;
    }

    private boolean allowedWorld(World w) { return plugin.smp().isSmp(w) || w.getName().startsWith("bskyblock_world"); }

    // ======================= koyma =======================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Def d = of(e.getItemInHand());
        if (d == null) return;
        Player p = e.getPlayer();
        String no = !allowedWorld(e.getBlock().getWorld()) ? "Mobilyayı adana ya da SMP'ye koyabilirsin." : d.royal() && !plugin.smp().isSmp(e.getBlock().getWorld()) ? "Bu eşya yalnız SMP'ye koyulur."
                : count(e.getBlock().getChunk()) >= PER_CHUNK ? "Bu alanda çok fazla mobilya var." : null;
        if (no != null) { e.setCancelled(true); p.sendMessage(pre() + "§c" + no); }
    }

    private int count(Chunk c) { int n = 0; for (Entity e : c.getEntities()) if (e instanceof ItemDisplay && of(e) != null) n++; return n; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaced(BlockPlaceEvent e) {
        Def d = of(e.getItemInHand());
        if (d == null) return;
        Block b = e.getBlockPlaced();
        Material was = b.getType();
        float yaw = Math.round((e.getPlayer().getLocation().getYaw() + 180) / (d.id().equals("heykel") || d.id().equals("saksi") ? 45f : 90f)) * (d.id().equals("heykel") || d.id().equals("saksi") ? 45f : 90f);
        KingdomManager.Kingdom k = plugin.kingdoms().of(e.getPlayer().getUniqueId());
        String model = MODEL_COLOR.contains(d.id()) ? d.id() + "_" + (k == null ? "kirmizi" : k.color().name()) : d.id();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (b.getType() != was) return; // baska eklenti geri almis
            b.setType(Material.BARRIER, false);
            float s = PackManager.MODELS.get(model).scale();
            b.getWorld().spawn(new Location(b.getWorld(), b.getX() + .5, b.getY(), b.getZ() + .5, yaw, 0), ItemDisplay.class, x -> {
                x.setItemStack(PackManager.model(new ItemStack(d.base()), model));
                x.setTransformation(new Transformation(new Vector3f(0, .5f, 0), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf()));
                x.getPersistentDataContainer().set(ID, PersistentDataType.STRING, d.id());
                if (d.id().equals("lamba")) x.setBrightness(new Display.Brightness(15, 15));
            });
            if (d.id().equals("lamba") && b.getRelative(0, 1, 0).getType().isAir()) b.getRelative(0, 1, 0).setType(Material.LIGHT, false);
        });
    }

    // ======================= sokme =======================
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (b == null || b.getType() != Material.BARRIER || !allowedWorld(b.getWorld())) return;
        Player p = e.getPlayer();
        ItemDisplay x = at(b);
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
            if (p.getGameMode() != GameMode.SURVIVAL || x == null) return;
            p.breakBlock(b); // BlockBreakEvent: ada / krallik korumasi karar verir, asagida toplanir
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || x == null || e.getHand() != EquipmentSlot.HAND || e.useInteractedBlock() == Event.Result.DENY || p.isSneaking()) return;
        Def d = of(x);
        if (d.seat() > 0 && e.getItem() == null) { e.setCancelled(true); sit(p, x, d); }
        else if (d.id().equals("top")) { e.setCancelled(true); fire(p, x); }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (b.getType() != Material.BARRIER) return;
        ItemDisplay x = at(b);
        if (x == null) return;
        Def d = of(x);
        x.remove();
        if (d.id().equals("lamba") && b.getRelative(0, 1, 0).getType() == Material.LIGHT) b.getRelative(0, 1, 0).setType(Material.AIR, false);
        for (Entity s : b.getWorld().getNearbyEntities(b.getLocation().add(.5, .5, .5), .6, 1, .6)) if (s.getPersistentDataContainer().has(SEAT)) { s.eject(); s.remove(); }
        b.getWorld().playSound(b.getLocation(), Sound.BLOCK_WOOD_BREAK, 1f, 1f);
        if (e.getPlayer().getGameMode() != GameMode.CREATIVE) b.getWorld().dropItemNaturally(b.getLocation().add(.5, .3, .5), item(d));
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (World w : Bukkit.getWorlds()) if (allowedWorld(w)) for (ItemDisplay x : w.getEntitiesByClass(ItemDisplay.class)) if (of(x) != null && x.getLocation().getBlock().getType() != Material.BARRIER) x.remove();
        }, 200L, 200L);
    }

    /** Ada silinince / alan temizlenince blogu kalmamis gorunumleri kaldir. */
    @EventHandler
    public void onLoad(EntitiesLoadEvent e) {
        for (Entity x : e.getEntities()) if (x instanceof ItemDisplay && of(x) != null && x.getLocation().getBlock().getType() != Material.BARRIER) x.remove();
    }

    // Mobilya esyasi eritilmesin, islenmesin, adi degistirilmesin
    @EventHandler public void onCraft(PrepareItemCraftEvent e) { for (ItemStack i : e.getInventory().getMatrix()) if (of(i) != null) { e.getInventory().setResult(null); return; } }
    @EventHandler public void onAnvil(PrepareAnvilEvent e) { for (ItemStack i : e.getInventory().getContents()) if (of(i) != null) { e.setResult(null); return; } }
    @EventHandler public void onBurn(FurnaceBurnEvent e) { if (of(e.getFuel()) != null) e.setCancelled(true); }

    // ======================= oturma =======================
    private void sit(Player p, ItemDisplay x, Def d) {
        if (p.isInsideVehicle() || plugin.combat().inCombat(p)) return;
        Location l = x.getLocation().add(0, d.seat(), 0);
        for (Entity s : l.getWorld().getNearbyEntities(l, .4, .6, .4)) if (s.getPersistentDataContainer().has(SEAT) && !s.isEmpty()) { p.sendActionBar("§cBurası dolu."); return; }
        ItemDisplay seat = l.getWorld().spawn(l, ItemDisplay.class, s -> { s.setPersistent(false); s.getPersistentDataContainer().set(SEAT, PersistentDataType.BYTE, (byte) 1); });
        if (!seat.addPassenger(p)) seat.remove();
    }

    @EventHandler
    public void onDismount(EntityDismountEvent e) {
        if (!e.getDismounted().getPersistentDataContainer().has(SEAT)) return;
        Entity seat = e.getDismounted();
        Bukkit.getScheduler().runTask(plugin, () -> {
            seat.remove();
            if (e.getEntity() instanceof Player p && p.isOnline() && !p.isDead() && p.getWorld().equals(seat.getWorld()) && p.getLocation().distanceSquared(seat.getLocation()) < 9) {
                Location l = seat.getLocation().getBlock().getLocation().add(.5, 1.05, .5); l.setYaw(p.getLocation().getYaw()); l.setPitch(p.getLocation().getPitch());
                p.teleport(l);
            }
        });
    }
    @EventHandler public void onQuit(PlayerQuitEvent e) { Entity v = e.getPlayer().getVehicle(); if (v != null && v.getPersistentDataContainer().has(SEAT)) { v.eject(); v.remove(); } }

    // ======================= savas topu =======================
    private void fire(Player p, ItemDisplay gun) {
        long now = System.currentTimeMillis(), ok = reload.getOrDefault(gun.getUniqueId(), 0L);
        if (!plugin.kingdoms().canBuild(p, gun.getLocation())) return;
        if (ok > now) { p.sendActionBar("§cTop dolduruluyor: §f" + ((ok - now) / 1000 + 1) + " sn"); return; }
        PlayerInventory inv = p.getInventory();
        if (!inv.containsAtLeast(new ItemStack(Material.GUNPOWDER), 3) || !inv.contains(Material.IRON_INGOT)) { p.sendActionBar("§cAteş için 3 barut ve 1 demir külçe gerekli."); return; }
        inv.removeItem(new ItemStack(Material.GUNPOWDER, 3), new ItemStack(Material.IRON_INGOT));
        reload.put(gun.getUniqueId(), now + 6000);
        // namlu oyuncunun baktigi yone doner
        float yaw = p.getLocation().getYaw();
        gun.setTeleportDuration(2);
        gun.setRotation(yaw, 0);
        double pitch = Math.toRadians(Math.max(-55, Math.min(-6, p.getLocation().getPitch() - 6))), y = Math.toRadians(yaw);
        Vector v = new Vector(-Math.sin(y) * Math.cos(pitch), -Math.sin(pitch), Math.cos(y) * Math.cos(pitch));
        Location at = gun.getLocation().add(0, 1, 0).add(v.clone().multiply(.9));
        World w = at.getWorld();
        plugin.pack().sound(at, "top_atis", Sound.ENTITY_GENERIC_EXPLODE, 3f, 1f);
        w.spawnParticle(Particle.LARGE_SMOKE, at, 25, .15, .15, .15, .04);
        w.spawnParticle(Particle.FLAME, at, 14, .1, .1, .1, .05);
        // geri tepme
        Transformation t = gun.getTransformation();
        gun.setInterpolationDelay(0); gun.setInterpolationDuration(1);
        gun.setTransformation(new Transformation(new Vector3f(0, .5f, -.28f), t.getLeftRotation(), t.getScale(), t.getRightRotation()));
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (gun.isValid()) { gun.setInterpolationDelay(0); gun.setInterpolationDuration(8); gun.setTransformation(new Transformation(new Vector3f(0, .5f, 0), t.getLeftRotation(), t.getScale(), t.getRightRotation())); } }, 3L);
        ItemDisplay ball = w.spawn(at, ItemDisplay.class, b -> {
            b.setPersistent(false); b.setTeleportDuration(1); b.setItemStack(PackManager.model(new ItemStack(Material.COAL_BLOCK), "gulle"));
            b.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(.5f, .5f, .5f), new Quaternionf()));
        });
        v.multiply(1.7);
        new org.bukkit.scheduler.BukkitRunnable() {
            int n;
            @Override public void run() {
                Location l = ball.getLocation();
                if (!ball.isValid() || ++n > 100 || !w.isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) { ball.remove(); cancel(); return; }
                var hit = w.rayTrace(l, v, v.length(), FluidCollisionMode.NEVER, true, .4, x -> x instanceof LivingEntity && !x.equals(p) && !(x instanceof ArmorStand));
                if (hit != null) { ball.remove(); cancel(); boom(p, hit.getHitPosition().toLocation(w)); return; }
                Location to = l.add(v);
                if (!w.isChunkLoaded(to.getBlockX() >> 4, to.getBlockZ() >> 4)) { ball.remove(); cancel(); return; }
                ball.teleport(to);
                w.spawnParticle(Particle.SMOKE, l, 3, .05, .05, .05, .01);
                v.setY(v.getY() - .045);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** Bloklara dokunmaz; hasar oyuncu vurmus gibi verilir, dost / mod / krallik kurallari aynen gecerlidir. */
    private void boom(Player p, Location l) {
        World w = l.getWorld();
        w.spawnParticle(Particle.EXPLOSION_EMITTER, l, 1);
        w.spawnParticle(Particle.LAVA, l, 12, .6, .3, .6, 0);
        w.playSound(l, Sound.ENTITY_GENERIC_EXPLODE, 2f, .9f);
        for (Entity e : w.getNearbyEntities(l, 4.5, 4.5, 4.5)) {
            if (!(e instanceof LivingEntity le) || e instanceof ArmorStand || e.equals(p)) continue;
            double d = le.getLocation().add(0, .9, 0).distance(l);
            if (d > 4.5) continue;
            double hp = le.getHealth() + le.getAbsorptionAmount();
            le.damage(4 + 10 * (1 - d / 4.5), p);
            if (le.getHealth() + le.getAbsorptionAmount() < hp && le.getLocation().toVector().subtract(l.toVector()).setY(0).lengthSquared() > 1e-6) le.setVelocity(le.getVelocity().add(le.getLocation().toVector().subtract(l.toVector()).setY(0).normalize().multiply(.7).setY(.45)));
        }
    }

    // ======================= magaza =======================
    private static final int[] HOME = {19, 20, 21, 22, 23, 24, 25, 28, 29}, ROYAL = {39, 40, 41};

    private void open(Player p) {
        Menu h = new Menu();
        h.inv = Bukkit.createInventory(h, 54, plugin.pack().title(p, "mobilya", "&6Mobilya Mağazası"));
        int a = 0, b = 0;
        for (Def d : DEFS.values()) {
            int slot = d.royal() ? ROYAL[b++] : HOME[a++];
            ItemStack it = item(d);
            ItemMeta m = it.getItemMeta();
            List<String> l = new ArrayList<>(m.getLore());
            l.add("");
            if (d.royal()) l.add(PisanCore.color("&7Yalnız SMP'de krallık üyelerine."));
            l.add(PisanCore.color("&7Fiyat: &6" + PisanCore.fmt(price(d)) + " Coin"));
            l.add(PisanCore.color("&eTıkla » Satın al"));
            m.setLore(l);
            it.setItemMeta(m);
            h.inv.setItem(slot, it);
            h.slots.put(slot, d.id());
        }
        h.inv.setItem(4, Util.icon(Material.OAK_DOOR, "&6Mobilya", "&7Adana ya da SMP'deki evine koy.", "&7Sol tıkla sök, eşya geri gelir.", "", "&7Bakiyen: &6" + PisanCore.fmt(Math.floor(plugin.store().get(p.getUniqueId()))) + " Coin",
                plugin.pack().has(p) ? "" : "&cSende 3D paket kapalı: normal blok görürsün. &f/3d"));
        p.openInventory(h.inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String id = h.slots.get(e.getRawSlot());
        if (id == null) return;
        Def d = DEFS.get(id);
        UUID u = p.getUniqueId();
        if (plugin.lobbyWorld(p.getWorld())) { p.sendMessage(pre() + "§cMobilyayı lobide alamazsın, önce adana ya da SMP'ye git."); return; }
        if (d.royal() && (!InventoryManager.SMP.equals(plugin.store().mode(u)) || plugin.kingdoms().of(u) == null)) { p.sendMessage(pre() + "§cBunu yalnız SMP'de krallık üyeleri alabilir."); return; }
        if (p.getInventory().firstEmpty() < 0) { p.sendMessage(pre() + "§cEnvanterinde boş yer yok."); return; }
        if (!plugin.store().withdraw(u, price(d))) { p.sendMessage(pre() + "§cYeterli Coin'in yok. §7(" + PisanCore.fmt(price(d)) + ")"); p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f); return; }
        p.getInventory().addItem(item(d));
        p.sendMessage(pre() + PisanCore.color(d.name()) + " §asatın alındı!");
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
    }

    @EventHandler public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length >= 2 && a[0].equalsIgnoreCase("ver") && s.hasPermission("pisancore.admin")) {
            Player t = a.length > 2 ? Bukkit.getPlayerExact(a[2]) : s instanceof Player x ? x : null;
            Def d = DEFS.get(a[1].toLowerCase(Locale.ROOT));
            if (t == null || d == null) { s.sendMessage(pre() + "§c/mobilya ver <" + String.join("|", DEFS.keySet()) + "> [oyuncu]"); return true; }
            t.getInventory().addItem(item(d));
            return true;
        }
        if (!(s instanceof Player p)) { s.sendMessage("Sadece oyuncular."); return true; }
        open(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("pisancore.admin")) return List.of();
        return a.length == 1 ? List.of("ver") : a.length == 2 ? new ArrayList<>(DEFS.keySet()) : a.length == 3 ? null : List.of();
    }
}
