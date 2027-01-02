package com.pisan.core;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * /aksesuar: sapka, maske, kanat ve evcil hayvanlar (yalniz gorunus; guc vermez, zirhin yerini almaz).
 * Coin ile bir kez alinir, iki modda da kullanilir. Rutbe aksesuarlari ucretsizdir; tac yalniz krallarindir ve kendiliginden takilir.
 */
public final class CosmeticManager implements Listener, CommandExecutor, TabCompleter {

    enum Kind { HAT, WING, PET }
    /** need: gerekli rutbe id'si, "kral" ya da null (satin alinir). */
    record Item(String id, Kind kind, String name, double price, Material flat, String need) {
        String icon() { return kind == Kind.HAT ? "sapka_" + id : kind == Kind.WING ? "ikon_kanat_" + id : "ikon_pet_" + id; }
        String key() { return kind.name().toLowerCase(Locale.ROOT) + "_" + id; }
    }

    private static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    private static void add(String id, Kind k, String name, double price, Material flat, String need) { Item i = new Item(id, k, name, price, flat, need); ITEMS.put(i.key(), i); }
    static {
        add("tac", Kind.HAT, "&6&lKral Tacı", 0, Material.GOLDEN_HELMET, "kral");
        add("kasket", Kind.HAT, "&aOyuncu Kasketi", 0, Material.LEATHER_HELMET, "oyuncu"); add("baret", Kind.HAT, "&bUsta Bareti", 0, Material.IRON_HELMET, "usta");
        add("tiara", Kind.HAT, "&dElit Tiarası", 0, Material.DIAMOND_HELMET, "elit"); add("defne", Kind.HAT, "&6Efsane Defnesi", 0, Material.GOLDEN_HELMET, "efsane");
        add("silindir", Kind.HAT, "&8Silindir Şapka", 10000, Material.BLACK_WOOL, null); add("kovboy", Kind.HAT, "&6Kovboy Şapkası", 10000, Material.LEATHER, null);
        add("tavsan", Kind.HAT, "&dTavşan Kulakları", 12000, Material.RABBIT_HIDE, null); add("noel", Kind.HAT, "&cYılbaşı Şapkası", 12000, Material.RED_WOOL, null);
        add("kulaklik", Kind.HAT, "&bOyuncu Kulaklığı", 15000, Material.NOTE_BLOCK, null); add("korsan", Kind.HAT, "&8Korsan Şapkası", 15000, Material.BLACK_BANNER, null);
        add("buyucu", Kind.HAT, "&5Büyücü Şapkası", 20000, Material.PURPLE_WOOL, null); add("tilki", Kind.HAT, "&6Tilki Maskesi", 20000, Material.SWEET_BERRIES, null);
        add("robot", Kind.HAT, "&fRobot Maskesi", 25000, Material.OBSERVER, null); add("kurukafa", Kind.HAT, "&fKurukafa Maskesi", 25000, Material.SKELETON_SKULL, null);
        add("boynuz", Kind.HAT, "&4Şeytan Boynuzu", 30000, Material.NETHER_WART, null); add("hale", Kind.HAT, "&eMelek Halesi", 40000, Material.GLOWSTONE_DUST, null);
        add("kelebek", Kind.WING, "&dKelebek Kanadı", 60000, Material.PINK_PETALS, null); add("melek", Kind.WING, "&fMelek Kanadı", 80000, Material.FEATHER, null);
        add("ejder", Kind.WING, "&4Ejder Kanadı", 100000, Material.PHANTOM_MEMBRANE, null); add("mekanik", Kind.WING, "&bMekanik Kanat", 125000, Material.ELYTRA, null); add("alev", Kind.WING, "&6Alev Kanadı", 150000, Material.BLAZE_POWDER, null);
        add("ari", Kind.PET, "&eArı", 40000, Material.HONEYCOMB, null); add("penguen", Kind.PET, "&fPenguen", 50000, Material.COD, null); add("hayalet", Kind.PET, "&fHayalet", 60000, Material.WHITE_WOOL, null);
        add("robot", Kind.PET, "&bMini Robot", 75000, Material.REDSTONE_LAMP, null); add("ejder", Kind.PET, "&aEjderha Yavrusu", 100000, Material.DRAGON_EGG, null);
    }

    private static final class Data { final Set<String> owned = new LinkedHashSet<>(); final Map<Kind, String> on = new EnumMap<>(Kind.class); }
    private static final class Menu implements InventoryHolder { Inventory inv; Kind tab; final Map<Integer, String> slots = new HashMap<>(); @Override public Inventory getInventory() { return inv; } }
    private static final class Pet { Rig rig; Location at; Entity host; double speed; }

    private final PisanCore plugin;
    private final File file;
    private final Map<UUID, Data> data = new HashMap<>();
    private final Map<UUID, Rig> wings = new HashMap<>();
    private final Map<UUID, TextDisplay> tags = new HashMap<>();
    private final Map<UUID, Pet> pets = new HashMap<>();
    private final Map<UUID, String> hats = new HashMap<>();
    private final Map<UUID, Long> pause = new HashMap<>(); // isinlanirken yolcu birakma
    private boolean dirty;
    private int tick;

    public CosmeticManager(PisanCore plugin) { this.plugin = plugin; this.file = new File(plugin.getDataFolder(), "cosmetics.yml"); }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private PackManager pack() { return plugin.pack(); }
    private double price(Item i) { return plugin.getConfig().getDouble("aksesuar-fiyat." + i.key(), i.price()); }

    public void load() {
        data.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) try {
            ConfigurationSection s = y.getConfigurationSection(k);
            Data d = new Data();
            d.owned.addAll(s.getStringList("owned"));
            for (Kind t : Kind.values()) if (s.isString("on." + t.name())) d.on.put(t, s.getString("on." + t.name()));
            data.put(UUID.fromString(k), d);
        } catch (IllegalArgumentException ignored) { }
    }

    public void save() {
        if (!dirty) return;
        dirty = false;
        YamlConfiguration y = new YamlConfiguration();
        data.forEach((id, d) -> { y.set(id + ".owned", new ArrayList<>(d.owned)); d.on.forEach((k, v) -> y.set(id + ".on." + k.name(), v)); });
        try { plugin.getDataFolder().mkdirs(); Util.save(y, file); } catch (IOException ex) { plugin.getLogger().severe("cosmetics.yml: " + ex.getMessage()); }
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 2L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::save, 6000L, 6000L);
    }

    public void shutdown() { save(); for (Rig r : wings.values()) r.remove(); for (TextDisplay t : tags.values()) t.remove(); for (Pet p : pets.values()) p.rig.remove(); }

    private Data data(UUID id) { return data.computeIfAbsent(id, x -> new Data()); }

    private boolean king(UUID id) { KingdomManager.Kingdom k = plugin.kingdoms() == null ? null : plugin.kingdoms().of(id); return k != null && k.king.equals(id); }

    private boolean can(UUID id, Item i) {
        if (i.need() == null) return data(id).owned.contains(i.key());
        return i.need().equals("kral") ? king(id) && InventoryManager.SMP.equals(plugin.store().mode(id)) : plugin.ranks().reached(id, i.need());
    }

    /** Takili olan; secim yapmamis kral tacini kendiliginden takar. "-" = bilerek cikarilmis. */
    private Item worn(UUID id, Kind k) {
        Data d = data.get(id);
        String s = d == null ? null : d.on.get(k);
        if (s == null && k == Kind.HAT && king(id)) s = "hat_tac";
        Item i = s == null ? null : ITEMS.get(s);
        return i != null && can(id, i) ? i : null;
    }

    // ======================= gorunum =======================
    private void tick() {
        tick++;
        if (tick % 10 == 0) for (Player p : Bukkit.getOnlinePlayers()) update(p);
        for (var it = wings.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !e.getValue().valid() || !e.getValue().any().getWorld().equals(p.getWorld())) { e.getValue().remove(); it.remove(); dropTag(e.getKey()); continue; }
            flap(p, e.getValue());
            glue(p, e.getValue());
        }
        for (var it = pets.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !e.getValue().rig.valid() || !e.getValue().at.getWorld().equals(p.getWorld())) { e.getValue().rig.remove(); it.remove(); continue; }
            follow(p, e.getValue());
        }
    }

    private boolean shown(Player p) {
        return pack().enabled() && !p.isDead() && p.getGameMode() != GameMode.SPECTATOR && !p.hasPotionEffect(PotionEffectType.INVISIBILITY) && !p.getWorld().getName().equals(DuelManager.WORLD);
    }

    /** Kafasinda gorunen bir aksesuar var mi. */
    boolean hatOn(Player p) { return hats.containsKey(p.getUniqueId()); }

    private void update(Player p) {
        UUID id = p.getUniqueId();
        boolean ok = shown(p);
        Item h = ok ? worn(id, Kind.HAT) : null, w = ok ? worn(id, Kind.WING) : null, t = ok ? worn(id, Kind.PET) : null;
        String was = hats.get(id), now = h == null ? null : h.icon();
        if (!Objects.equals(was, now)) {
            if (now == null) { hats.remove(id); pack().look(p, EquipmentSlot.HEAD, null); }
            else { hats.put(id, now); pack().look(p, EquipmentSlot.HEAD, PackManager.item(now)); }
        }
        if (p.isGliding() || p.isSwimming() || p.isSleeping() || p.isInsideVehicle() || p.isRiptiding() || pause.getOrDefault(id, 0L) > System.currentTimeMillis()) w = null;
        Rig r = wings.get(id);
        if (r != null && (w == null || !r.type.equals("kanat_" + w.id()))) { wings.remove(id).remove(); dropTag(id); r = null; }
        if (r == null && w != null && PackManager.canGlue()) {
            r = new Rig("kanat_" + w.id(), p.getLocation(), .95f, 1);
            r.lift = -.42f; r.back = .17f;
            wings.put(id, r);
            tags.put(id, tag(p));
        }
        Pet q = pets.get(id);
        if (q != null && (t == null || !q.rig.type.equals("pet_" + t.id()))) { pets.remove(id).rig.remove(); q = null; }
        if (q == null && t != null) { q = new Pet(); q.at = p.getLocation().add(0, .2, 0); q.rig = new Rig("pet_" + t.id(), q.at, .62f, 3); pets.put(id, q); }
    }

    /** Ustunde binici gorunen oyuncunun isim etiketi istemcide kaybolur; yerine ayni gorunuslu bir yazi konur. */
    private TextDisplay tag(Player p) {
        TextDisplay t = p.getWorld().spawn(p.getLocation(), TextDisplay.class, x -> {
            x.setVisibleByDefault(false);
            x.setPersistent(false);
            x.setBillboard(Display.Billboard.CENTER);
            x.setTeleportDuration(1);
            x.setBrightness(new Display.Brightness(15, 15));
            x.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(0, .38f, 0), new org.joml.Quaternionf(), new org.joml.Vector3f(1, 1, 1), new org.joml.Quaternionf()));
        });
        pack().only3d(t);
        p.hideEntity(plugin, t);
        return t;
    }
    private void dropTag(UUID id) { TextDisplay t = tags.remove(id); if (t != null) t.remove(); }

    private void glue(Player p, Rig r) {
        TextDisplay t = tags.get(p.getUniqueId());
        List<Entity> all = new ArrayList<>(r.displays());
        if (t != null && t.isValid()) all.add(t);
        Location at = p.getLocation();
        at.setPitch(0);
        // Istemci konumu biniciden alir; sunucudaki konum yalniz gorus mesafesi icin yakin tutulur
        if (tick % 20 == 0 || r.any().getLocation().distanceSquared(at) > 16) for (Entity e : all) { Location l = at.clone(); l.setYaw(e.getYaw()); e.teleport(l); }
        if (tick % 10 == 0 || r.any().getTicksLived() < 8) pack().glue(p, all);
        if (t != null && tick % 10 == 0) {
            var team = p.getScoreboard().getEntryTeam(p.getName());
            if (team == null) team = Bukkit.getScoreboardManager().getMainScoreboard().getEntryTeam(p.getName());
            t.setText(p.isSneaking() ? "" : team == null ? p.getName() : team.getPrefix() + team.getColor() + p.getName() + team.getSuffix());
            p.hideEntity(plugin, t);
        }
    }

    private void flap(Player p, Rig r) {
        r.yaw(p.getBodyYaw());
        r.lift = p.isSneaking() ? -.52f : -.42f;
        if (tick % 4 != 0) return;
        boolean run = p.isSprinting() || !p.isOnGround();
        double a = Math.sin(tick * (run ? .55 : .16)) * (run ? 22 : 9) + (run ? 24 : 16);
        r.pose(k -> Rig.rot(0, k.equals("sag") ? -a : a, 0), 9);
    }

    private void follow(Player p, Pet q) {
        Location pl = p.getLocation();
        boolean walk = q.rig.type.equals("pet_penguen");
        Vector side = pl.getDirection().setY(0);
        if (side.lengthSquared() < 1e-4) side = new Vector(0, 0, 1);
        side.normalize();
        Location want = pl.clone().add(side.clone().multiply(-.5)).add(new Vector(-side.getZ(), 0, side.getX()).multiply(1.15));
        if (!walk) want.add(0, 1.05 + Math.sin(tick * .12) * .12, 0);
        double d = q.at.distance(want);
        if (d > 14) q.at = want.clone();
        Vector mv = want.toVector().subtract(q.at.toVector());
        double k = d > 1.2 ? .3 : d > .25 ? .16 : .06;
        q.speed = q.speed * .6 + (d * k) * .4;
        q.at.add(mv.clone().multiply(k));
        if (walk) q.at.setY(pl.getY() + (q.speed > .03 ? Math.abs(Math.sin(tick * .5)) * .1 : 0));
        float yaw = q.speed > .06 ? (float) Math.toDegrees(Math.atan2(-mv.getX(), mv.getZ())) : pl.getYaw();
        float diff = ((yaw - q.at.getYaw()) % 360 + 540) % 360 - 180;
        q.at.setYaw(q.at.getYaw() + diff * .25f); q.at.setPitch(0);
        if (d > .02 || Math.abs(diff) > 1) q.rig.move(q.at);
        double t = tick, run = Math.min(1, q.speed * 6);
        String type = q.rig.type;
        q.rig.pose(n -> switch (type) {
            case "pet_ari" -> n.equals("govde") ? Rig.rot(-10 * run, 0, Math.sin(t * .2) * 4) : Rig.rot(0, 0, (n.equals("sag") ? 1 : -1) * (tick % 4 < 2 ? 38 : -12));
            case "pet_ejder" -> switch (n) {
                case "sag", "sol" -> Rig.rot(0, 0, (n.equals("sag") ? 1 : -1) * (12 + Math.sin(t * (.3 + run * .25)) * 34));
                case "kuyruk" -> Rig.rot(8, Math.sin(t * .15) * 18, 0);
                case "kafa" -> Rig.rot(Math.sin(t * .1) * 5, Math.sin(t * .07) * 10, 0);
                default -> Rig.Pose.ZERO; };
            case "pet_robot" -> switch (n) {
                case "kafa" -> Rig.rot(0, Math.sin(t * .06) * 22, 0);
                case "sag", "sol" -> Rig.rot(-20 * run + Math.sin(t * .14 + (n.equals("sag") ? 0 : 3)) * 14, 0, 0);
                default -> Rig.rot(-8 * run, 0, 0); };
            case "pet_hayalet" -> switch (n) {
                case "etek" -> Rig.rot(18 * run + Math.sin(t * .15) * 6, 0, 0);
                case "sag", "sol" -> Rig.rot(0, 0, (n.equals("sag") ? 1 : -1) * Math.sin(t * .13) * 22);
                default -> Rig.rot(0, 0, Math.sin(t * .09) * 4); };
            default -> switch (n) { // penguen: paytak yuruyus
                case "sag", "sol" -> Rig.rot(0, 0, (n.equals("sag") ? 1 : -1) * (10 + run * 25 + Math.sin(t * .5) * 12 * run));
                case "ayaksag", "ayaksol" -> Rig.rot(0, 0, 0, 0, Math.max(0, Math.sin(t * .5 + (n.equals("ayaksag") ? 0 : Math.PI))) * 1.6 * run, 0);
                case "kafa" -> Rig.rot(0, Math.sin(t * .05) * 16, Math.sin(t * .5) * 5 * run);
                default -> Rig.rot(0, 0, Math.sin(t * .5) * 7 * run); };
        }, 3);
    }

    /** Isinlanirken kanat kaldirilir, yeni yerde tekrar takilir. */
    private void drop(Player p) { pause.put(p.getUniqueId(), System.currentTimeMillis() + 700); Rig r = wings.remove(p.getUniqueId()); if (r != null) r.remove(); dropTag(p.getUniqueId()); }

    @EventHandler(priority = EventPriority.LOWEST) public void onTeleport(PlayerTeleportEvent e) { drop(e.getPlayer()); }
    @EventHandler public void onDeath(PlayerDeathEvent e) { drop(e.getEntity()); }
    @EventHandler public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        drop(e.getPlayer()); hats.remove(id); pause.remove(id);
        Pet q = pets.remove(id); if (q != null) q.rig.remove();
    }

    // ======================= menu =======================
    private static final int[] SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};

    private void open(Player p, Kind tab) {
        Menu h = new Menu();
        h.tab = tab;
        h.inv = Bukkit.createInventory(h, 54, pack().title(p, "aksesuar", tab == Kind.HAT ? "&5Aksesuar: Şapkalar" : tab == Kind.WING ? "&5Aksesuar: Kanatlar" : "&5Evcil Hayvanlar"));
        tab(h, p, 2, Kind.HAT, "&dŞapkalar ve maskeler", Material.LEATHER_HELMET, "sapka_silindir"); tab(h, p, 4, Kind.WING, "&dKanatlar", Material.ELYTRA, "ikon_kanat_melek"); tab(h, p, 6, Kind.PET, "&dEvcil hayvanlar", Material.BONE, "ikon_pet_ejder");
        UUID id = p.getUniqueId();
        Item on = worn(id, tab);
        int n = 0;
        for (Item i : ITEMS.values()) {
            if (i.kind() != tab || n >= SLOTS.length) continue;
            boolean can = can(id, i);
            List<String> l = new ArrayList<>();
            if (i.need() != null) l.add(i.need().equals("kral") ? "&7Yalnız SMP'de &6krallık kuran kral &7takabilir." : "&7Gerekli rütbe: " + plugin.ranks().prefixOf(i.need()));
            else if (!can) l.add("&7Fiyat: &6" + PisanCore.fmt(price(i)) + " Coin");
            l.add("");
            l.add(i == on ? "&a&lTAKILI &8- &eTıkla » Çıkar" : can ? "&eTıkla » Tak" : i.need() == null ? "&eTıkla » Satın al" : "&cKilitli");
            int slot = SLOTS[n++];
            h.inv.setItem(slot, pack().icon(p, Util.icon(i.flat(), i.name(), l), i.icon()));
            h.slots.put(slot, i.key());
        }
        List<String> info = new ArrayList<>(List.of("&7Aksesuarlar sadece görünüştür,", "&7güç vermez ve kaskının yerini almaz.", "&7Skyblock ve SMP'de ortaktır.", "", "&7Bakiyen: &6" + PisanCore.fmt(Math.floor(plugin.store().get(id))) + " Coin"));
        if (!pack().has(p)) { info.add(""); info.add("&cSende 3D paket kapalı, aksesuarları göremezsin."); info.add("&eAçmak için &f/3d"); }
        h.inv.setItem(49, Util.icon(Material.BOOK, "&eBilgi", info));
        p.openInventory(h.inv);
    }

    private void tab(Menu h, Player p, int slot, Kind k, String name, Material flat, String model) {
        h.inv.setItem(slot, pack().icon(p, Util.icon(flat, name, h.tab == k ? "&aAçık" : "&eTıkla"), model));
        h.slots.put(slot, "tab_" + k.name());
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String k = h.slots.get(e.getRawSlot());
        if (k == null) return;
        if (k.startsWith("tab_")) { open(p, Kind.valueOf(k.substring(4))); return; }
        Item i = ITEMS.get(k);
        UUID id = p.getUniqueId();
        Data d = data(id);
        if (!can(id, i)) {
            if (i.need() != null) { p.sendMessage(pre() + "§cBu aksesuar kilitli."); return; }
            if (!plugin.store().withdraw(id, price(i))) { p.sendMessage(pre() + "§cYeterli Coin'in yok. §7(" + PisanCore.fmt(price(i)) + ")"); p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f); return; }
            d.owned.add(i.key());
            p.sendMessage(pre() + PisanCore.color(i.name()) + " §asatın alındı ve takıldı!");
        } else if (i == worn(id, i.kind())) {
            d.on.put(i.kind(), "-"); dirty = true;
            update(p); open(p, h.tab);
            return;
        }
        d.on.put(i.kind(), i.key());
        dirty = true;
        save();
        update(p);
        if (pack().has(p)) p.playSound(p.getLocation(), "pisan:" + (i.kind() == Kind.WING ? "kanat" : i.id().equals("robot") ? "robot_bip" : i.id().equals("tac") ? "kral_boru" : "kristal"), 1f, 1f);
        else p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_GENERIC, 1f, 1f);
        open(p, h.tab);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Sadece oyuncular."); return true; }
        open(p, cmd.getName().equals("evcil") ? Kind.PET : a.length > 0 && a[0].startsWith("kanat") ? Kind.WING : Kind.HAT);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) { return cmd.getName().equals("aksesuar") && a.length == 1 ? List.of("sapka", "kanat") : List.of(); }
}
