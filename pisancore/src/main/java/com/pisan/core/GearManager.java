package com.pisan.core;

import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.block.*;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.command.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.inventory.meta.trim.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.*;
import org.bukkit.util.Vector;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Pisan seti (/pisan): ozel gucleri olan zirh, silah ve aletler + hic silinmeyen Sonsuz Pisan Kazma.
 * Sureli olanlar Pisan Kazma gibi calisir: tekrar almak sureyi uzatir, suresi dolan esya yok olur (minutes: 0 = kalici).
 * Zirh gercekte ametist suslu netherite'tir; 3B paketi olanlar ona ozel kaski ve dokuyu gorur.
 */
public final class GearManager implements Listener, CommandExecutor, TabCompleter {

    enum Gear {
        KASK("Pisan Kask", Material.NETHERITE_HELMET, EquipmentSlot.HEAD, 1, 8000, "&7Karanlıkta görürsün.", "&7Su altında uzun nefes, hızlı kazı."),
        GOGUSLUK("Pisan Göğüslük", Material.NETHERITE_CHESTPLATE, EquipmentSlot.CHEST, 2, 12000, "&c+2 kalp"),
        PANTOLON("Pisan Pantolon", Material.NETHERITE_LEGGINGS, EquipmentSlot.LEGS, 3, 10000, "&7Ateş ve lav seni yakmaz.", "&7Eğilirken hızlı yürürsün."),
        BOT("Pisan Bot", Material.NETHERITE_BOOTS, EquipmentSlot.FEET, 4, 8000, "&b+%10 yürüme hızı", "&7Düşme hasarı çok az, suda hızlı."),
        KILIC("Pisan Kılıç", Material.NETHERITE_SWORD, null, 10, 10000, "&dSağ tık: Ametist Dalgası", "&7Önündeki 6 bloktaki düşmanlara vurur ve iter.", "&7Bekleme: &f8 sn"),
        YAY("Pisan Yay", Material.BOW, null, 11, 10000, "&dTam gerince 3 ok birden atar.", "&7Tek ok yeter, bitmez."),
        BALTA("Pisan Balta", Material.NETHERITE_AXE, null, 14, 6000, "&dBir kütük kırınca bütün ağaç devrilir.", "&7Eğilirken (SHIFT) tek blok kırar."),
        KUREK("Pisan Kürek", Material.NETHERITE_SHOVEL, null, 15, 5000, "&dBaktığın yüzde 3x3 = 9 blok kazar.", "&7Eğilirken (SHIFT) tek blok kazar."),
        CAPA("Pisan Çapa", Material.NETHERITE_HOE, null, 16, 5000, "&d3x3 olgun ekini biçer ve yeniden eker.", "&7Olgunlaşmamış ekine dokunmaz."),
        SONSUZ("Sonsuz Pisan Kazma", Material.NETHERITE_PICKAXE, null, 22, 500000, "&dDerin taşı bile tek vuruşta kırar.", "&7Tek blok kırar.", "&aSilinmez, kırılmaz, ölünce düşmez."),
        GHAST("Hızlı Mutlu Ghast", Util.mat("HAPPY_GHAST_SPAWN_EGG", Material.GHAST_SPAWN_EGG), null, 12, 35000, "&dNormalinden 2 kat hızlı uçar.", "&74 kişi taşır, koşumu takılı gelir.", "&aSana bağlıdır: sen ve kralın sürer,", "&akrallığındakiler yolcu olarak biner.", "&eYere sağ tıkla: ghastın çıkar.", "&7Eğilip (SHIFT) sağ tıkla: envanterine geri al.", "&8Ölürse geri gelmez."),
        /** Menude yok, yalniz kasadan. */
        AT("Şimşek At", Material.HORSE_SPAWN_EGG, null, -5, 0, "&dÇok hızlı koşar, 7 blok zıplar.", "&7Evcil ve eyeri takılı gelir.", "&eYere sağ tıkla: atın çıkar.", "&8Ölürse geri gelmez.");

        final String id = name().toLowerCase(Locale.ROOT), title; final Material mat; final EquipmentSlot slot; final int at; final double price; final List<String> perks;
        Gear(String t, Material m, EquipmentSlot s, int at, double price, String... perks) { title = t; mat = m; slot = s; this.at = at; this.price = price; this.perks = List.of(perks); }
        static Gear of(String s) { for (Gear g : values()) if (g.id.equalsIgnoreCase(s)) return g; return null; }
    }
    private static final List<Gear> ARMOR = List.of(Gear.KASK, Gear.GOGUSLUK, Gear.PANTOLON, Gear.BOT);
    private static final int SET = 7, KAZMA = 13;

    private static final class Menu implements InventoryHolder { Inventory inv; Gear sure; @Override public Inventory getInventory() { return inv; } }

    private final PisanCore plugin;
    private final NamespacedKey type, until, bonus, harness, label;
    private final Set<UUID> busy = new HashSet<>();
    private final Map<UUID, Long> wave = new HashMap<>(), shield = new HashMap<>();
    private final Map<UUID, EnumMap<EquipmentSlot, Gear>> shown = new HashMap<>(); // paketi olanlara gosterilen parcalar

    public GearManager(PisanCore plugin) {
        this.plugin = plugin;
        type = new NamespacedKey(plugin, "pisan_esya"); until = new NamespacedKey(plugin, "pisan_esya_bitis"); bonus = new NamespacedKey(plugin, "pisan_set"); harness = new NamespacedKey(plugin, "pisan_ghast_kosum"); label = new NamespacedKey(plugin, "pisan_ghast_ad");
    }

    public void start() { Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L); }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private double cfg(String k, double d) { return plugin.getConfig().getDouble("pisan-set." + k, d); }
    private double price(Gear g) { return cfg("prices." + g.id, g.price); }
    private double setPrice() { return cfg("prices.set", 30000); }
    private long minutes(Gear g) { return g == Gear.SONSUZ || beast(g) ? 0 : (long) cfg("minutes", 60); }
    private static String coin(double d) { return PisanCore.fmt(d) + " Coin"; }

    // ======================= esya =======================
    Gear type(ItemStack it) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return null;
        String s = it.getItemMeta().getPersistentDataContainer().get(type, PersistentDataType.STRING);
        return s == null ? null : Gear.of(s);
    }
    /** Bitis zamani (ms); kalici esyada Long.MAX_VALUE. */
    private long end(ItemStack it) { Long t = it.getItemMeta().getPersistentDataContainer().get(until, PersistentDataType.LONG); return t == null ? Long.MAX_VALUE : t; }
    /** Suresi gecmemis Pisan esyasi; degilse null. */
    private Gear live(ItemStack it) { Gear g = type(it); return g != null && end(it) > System.currentTimeMillis() ? g : null; }
    boolean timed(ItemStack it) { return type(it) != null && end(it) != Long.MAX_VALUE; }
    /** Sureli Pisan esyasinin (kazma dahil) bitis zamani; digerlerinde Long.MAX_VALUE. */
    long ends(ItemStack it) { return plugin.pickaxe().is(it) ? plugin.pickaxe().end(it) : type(it) == null ? Long.MAX_VALUE : end(it); }
    /** Ozel Pisan esyasi mi, ya da icinde var mi (shulker, kese): yalniz /ah'ta satilir; takas ve sandik dukkani almaz. */
    boolean special(ItemStack it) { return it != null && (type(it) != null || plugin.pickaxe().is(it) || inside(it).stream().anyMatch(this::special)); }
    /** Shulker, sandik ya da kese esyasinin icindekiler. */
    static List<ItemStack> inside(ItemStack it) {
        ItemMeta m = it.hasItemMeta() ? it.getItemMeta() : null; List<ItemStack> l = new ArrayList<>();
        if (m instanceof org.bukkit.inventory.meta.BlockStateMeta b && b.hasBlockState() && b.getBlockState() instanceof org.bukkit.block.Container c) for (ItemStack x : c.getInventory().getContents()) if (x != null) l.add(x);
        if (m instanceof org.bukkit.inventory.meta.BundleMeta b) l.addAll(b.getItems());
        return l;
    }

    private void stamp(ItemStack it, Gear g, long end) {
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(PisanCore.color((g == Gear.SONSUZ ? "&6&l" : "&d&l") + g.title));
        List<String> lore = new ArrayList<>();
        for (String s : g.perks) lore.add(PisanCore.color(s));
        if (g.slot != null) for (String s : setLore()) lore.add(PisanCore.color(s));
        if (end != Long.MAX_VALUE) {
            lore.add(""); lore.add(PisanCore.color("&7Bitiş: &e" + DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(Util.TZ).format(Instant.ofEpochMilli(end))));
            m.getPersistentDataContainer().set(until, PersistentDataType.LONG, end);
        }
        m.setLore(lore);
        m.setUnbreakable(true);
        m.addItemFlags(ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ARMOR_TRIM);
        m.getPersistentDataContainer().set(type, PersistentDataType.STRING, g.id);
        if (!beast(g)) PackManager.model(m, "pisan_" + g.id);
        it.setItemMeta(m);
    }
    private static List<String> setLore() { return List.of("", "&dSet gücü (4 parça):", "&8• &c+2 kalp", "&8• &7Canın azalınca &dAmetist Kalkanı &8(90 sn)"); }

    private ItemStack make(Gear g, long end) {
        ItemStack it = new ItemStack(g.mat);
        ItemMeta m = it.getItemMeta();
        if (g.slot != null) {
            m.addEnchant(Enchantment.PROTECTION, 5, true);
            if (m instanceof ArmorMeta a) a.setTrim(new ArmorTrim(TrimMaterial.AMETHYST, TrimPattern.SILENCE));
            if (g == Gear.GOGUSLUK) attr(m, g, Attribute.MAX_HEALTH, 4, AttributeModifier.Operation.ADD_NUMBER);
            if (g == Gear.BOT) attr(m, g, Attribute.MOVEMENT_SPEED, .1, AttributeModifier.Operation.ADD_SCALAR);
        }
        switch (g) {
            case KASK -> { m.addEnchant(Enchantment.RESPIRATION, 3, true); m.addEnchant(Enchantment.AQUA_AFFINITY, 1, true); }
            case PANTOLON -> m.addEnchant(Enchantment.SWIFT_SNEAK, 3, true);
            case BOT -> { m.addEnchant(Enchantment.FEATHER_FALLING, 5, true); m.addEnchant(Enchantment.DEPTH_STRIDER, 3, true); }
            case KILIC -> { m.addEnchant(Enchantment.SHARPNESS, 6, true); m.addEnchant(Enchantment.LOOTING, 4, true); m.addEnchant(Enchantment.SWEEPING_EDGE, 3, true); }
            case YAY -> { m.addEnchant(Enchantment.POWER, 6, true); m.addEnchant(Enchantment.INFINITY, 1, true); }
            case BALTA -> { m.addEnchant(Enchantment.EFFICIENCY, 5, true); m.addEnchant(Enchantment.SHARPNESS, 5, true); }
            case KUREK -> m.addEnchant(Enchantment.EFFICIENCY, 5, true);
            case CAPA -> { m.addEnchant(Enchantment.EFFICIENCY, 5, true); m.addEnchant(Enchantment.FORTUNE, 4, true); }
            case SONSUZ -> { m.addEnchant(Enchantment.EFFICIENCY, 10, true); m.addEnchant(Enchantment.FORTUNE, 5, true); }
            default -> { }
        }
        it.setItemMeta(m);
        stamp(it, g, end);
        return it;
    }

    /** Esyaya ozellik eklenince vanilla zirh degerleri silinir; onlari da yazar. */
    private void attr(ItemMeta m, Gear g, Attribute a, double v, AttributeModifier.Operation op) {
        g.mat.getDefaultAttributeModifiers(g.slot).forEach(m::addAttributeModifier);
        m.addAttributeModifier(a, new AttributeModifier(new NamespacedKey(plugin, "pisan_" + g.id), v, op, g.slot.getGroup()));
    }

    /** Giyilebiliyorsa giydirir, yoksa envantere koyar. */
    private void hand(Player p, ItemStack it, Gear g) {
        PlayerInventory inv = p.getInventory();
        if (!p.isDead() && g.slot != null && inv.getItem(g.slot).getType().isAir()) { inv.setItem(g.slot, it); return; }
        for (ItemStack x : p.isDead() ? List.of(it) : inv.addItem(it).values()) p.getWorld().dropItem(p.getLocation(), x, d -> { d.setOwner(p.getUniqueId()); d.setUnlimitedLifetime(true); });
    }

    // ======================= satin alma =======================
    private int find(Player p, Gear g) { PlayerInventory inv = p.getInventory(); for (int i = 0; i < inv.getSize(); i++) if (live(inv.getItem(i)) == g) return i; return -1; }

    private void buy(Player p, List<Gear> list, double cost, String name) {
        PlayerInventory inv = p.getInventory();
        if (plugin.lobbyWorld(p.getWorld())) { p.sendMessage(pre() + "§cLobide alamazsın, önce adana ya da SMP'ye git."); return; }
        if (list.contains(Gear.SONSUZ) && find(p, Gear.SONSUZ) >= 0) { p.sendMessage(pre() + "§eSonsuz Pisan Kazma zaten sende. §7Silinmez, bir tane yeter."); return; }
        int need = 0, free = 0;
        for (Gear g : list) if ((find(p, g) < 0 || g == Gear.GHAST) && !(g.slot != null && inv.getItem(g.slot).getType().isAir())) need++;
        for (ItemStack x : inv.getStorageContents()) if (x == null || x.getType().isAir()) free++;
        if (free < need) { p.sendMessage(pre() + "§cEnvanterinde " + need + " boş yer olmalı."); return; }
        if (!plugin.store().withdraw(p.getUniqueId(), cost)) { p.sendMessage(pre() + "§c" + name + " §6" + coin(cost) + "§c. Sende §6" + coin(Math.floor(plugin.store().get(p.getUniqueId()))) + " §cvar."); return; }
        boolean longer = false; long min = 0;
        for (Gear g : list) {
            min = minutes(g); int i = find(p, g);
            if (i >= 0 && min > 0 && timed(inv.getItem(i))) { ItemStack it = inv.getItem(i); stamp(it, g, end(it) + min * 60_000L); inv.setItem(i, it); longer = true; }
            else hand(p, make(g, min > 0 ? System.currentTimeMillis() + min * 60_000L : Long.MAX_VALUE), g);
        }
        p.sendMessage(pre() + "§d" + name + (longer ? " §asüresi §f" + min + " dk §auzadı." : " §asenin!" + (min > 0 ? " §7Süre: §f" + min + " dk" : g(list) ? " §7Yere sağ tıklayınca ghastın çıkar." : " §7Kalıcı, hiç silinmez.")) + " §7(-" + coin(cost) + ")");
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1f);
        Bukkit.getScheduler().runTask(plugin, () -> dress(p));
    }

    private static boolean g(List<Gear> l) { return l.contains(Gear.GHAST); }

    void open(Player p) { open(p, null); }
    /** sure: pahali esyanin ilk tiki yapildi, ikincisi alir. */
    private void open(Player p, Gear sure) {
        Menu h = new Menu(); h.sure = sure;
        h.inv = Bukkit.createInventory(h, 27, plugin.pack().title(p, "kazma", "&5Pisan Seti"));
        for (Gear g : Gear.values()) if (g.at >= 0) {
            List<String> l = new ArrayList<>(g.perks);
            if (g.slot != null) l.addAll(setLore());
            l.add(""); l.add("&7Süre: &f" + (minutes(g) > 0 ? minutes(g) + " dakika" : "sınırsız")); l.add("&7Ücret: &6" + coin(price(g))); l.add("");
            if (dear(g)) l.add(sure == g ? "&a&lOnaylamak için tekrar tıkla" : "&eTıkla ve al"); else { l.add("&eTıkla ve al"); if (minutes(g) > 0) l.add("&8Sende varsa süresi uzar."); }
            ItemStack ic = Util.icon(g.mat, (g == Gear.SONSUZ ? "&6&l" : "&d&l") + g.title, l);
            h.inv.setItem(g.at, g == Gear.GHAST ? ic : plugin.pack().icon(p, ic, "pisan_" + g.id));
        }
        double sum = ARMOR.stream().mapToDouble(this::price).sum();
        h.inv.setItem(SET, Util.icon(Material.AMETHYST_CLUSTER, "&d&lTüm Zırh Seti", "&74 parça birden.", "", "&7Ücret: &6" + coin(setPrice()) + (sum > setPrice() ? " &8(tek tek " + PisanCore.fmt(sum) + ")" : ""), "", "&eTıkla ve al"));
        h.inv.setItem(KAZMA, plugin.pickaxe().icon(p));
        h.inv.setItem(26, Util.icon(Material.SUNFLOWER, "&6Bakiyen", "&f" + coin(Math.floor(plugin.store().get(p.getUniqueId())))));
        p.openInventory(h.inv);
    }

    @EventHandler
    public void onMenu(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int s = e.getRawSlot();
        if (s == SET) { p.closeInventory(); buy(p, ARMOR, setPrice(), "Pisan Zırh Seti"); return; }
        if (s == KAZMA) { p.closeInventory(); plugin.pickaxe().buy(p); return; }
        for (Gear g : Gear.values()) if (g.at == s) {
            if (dear(g) && h.sure != g) { open(p, g); return; } // pahali: iki tik
            p.closeInventory(); buy(p, List.of(g), price(g), g.title);
        }
    }
    @EventHandler
    public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }

    private static boolean beast(Gear g) { return g == Gear.GHAST || g == Gear.AT; }
    /** Simsek At ya da Hizli Ghast yumurtasi mi (krallik topraklarinda da birakilabilir). */
    boolean mount(ItemStack it) { return beast(type(it)); }
    private static boolean dear(Gear g) { return g == Gear.SONSUZ || g == Gear.GHAST; }

    // ======================= binekler =======================
    /** Yumurta yere tiklaninca kosumlu, yetiskin, hizli ghast ya da eyerli at. Ada ve krallik korumalari daha once calisir (esya kullanimi yasaksa cikmaz). */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGhast(PlayerInteractEvent e) {
        Gear kind = type(e.getItem());
        if (!e.getAction().isRightClick() || !beast(kind)) return;
        boolean no = e.getAction() != Action.RIGHT_CLICK_BLOCK || e.useItemInHand() == Event.Result.DENY;
        e.setCancelled(true); // normal yumurta gibi davranmasin (spawner turu de degismesin)
        if (no || e.getHand() == null) return;
        Player p = e.getPlayer(); World w = p.getWorld();
        if (plugin.lobbyWorld(w) || w.getName().equals(DuelManager.WORLD) || BossManager.arenaMode(w) != null) { p.sendMessage(pre() + "§cBinek burada çıkmaz. §7Adanda ya da SMP'de dene."); return; }
        Block b = e.getClickedBlock().getRelative(e.getBlockFace()); Location at = null;
        double half = kind == Gear.GHAST ? 2 : .7, tall = kind == Gear.GHAST ? 4 : 1.6;
        for (int y = 0; y <= (kind == Gear.GHAST ? 6 : 1) && at == null; y++) {
            Location l = b.getLocation().add(.5, y, .5);
            if (!w.hasCollisionsIn(new org.bukkit.util.BoundingBox(l.getX() - half, l.getY(), l.getZ() - half, l.getX() + half, l.getY() + tall, l.getZ() + half))) at = l;
        }
        if (at == null) { p.sendMessage(pre() + "§cBurası dar, sığmıyor. §7Açık bir yerde dene."); return; }
        at.setYaw(p.getYaw());
        if (!(kind == Gear.GHAST ? ghast(p, w, at, e.getItem()) : horse(p, w, at))) { p.sendMessage(pre() + "§cBurada çıkamadı."); return; }
        if (p.getGameMode() != GameMode.CREATIVE) { ItemStack it = p.getInventory().getItem(e.getHand()); it.setAmount(it.getAmount() - 1); p.getInventory().setItem(e.getHand(), it); }
        w.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, .8f);
    }

    private boolean horse(Player p, World w, Location at) {
        if (!(w.spawnEntity(at, EntityType.HORSE, CreatureSpawnEvent.SpawnReason.CUSTOM) instanceof Horse h) || !h.isValid()) return false;
        h.setAdult(); h.setOwner(p); h.setTamed(true);
        h.setColor(Horse.Color.BLACK); h.setStyle(Horse.Style.WHITE);
        set(h, Attribute.MOVEMENT_SPEED, cfg("horse-speed", .45)); set(h, Attribute.JUMP_STRENGTH, cfg("horse-jump", 1.2)); // oyundaki en iyi at: .3375 ve 1.0
        set(h, Attribute.SAFE_FALL_DISTANCE, 12); set(h, Attribute.MAX_HEALTH, 30); h.setHealth(30);
        h.getInventory().setSaddle(new ItemStack(Material.SADDLE));
        h.setCustomName(PisanCore.color("&b" + p.getName() + " &7• &bŞimşek At"));
        p.sendMessage(pre() + "§bŞimşek Atın hazır! §7Zıplama tuşunu basılı tut, yükseğe zıpla.");
        return true;
    }
    private static void set(LivingEntity e, Attribute a, double v) { AttributeInstance i = e.getAttribute(a); if (i != null) i.setBaseValue(v); }

    private boolean ghast(Player p, World w, Location at, ItemStack egg) {
        if (!(w.spawnEntity(at, EntityType.valueOf("HAPPY_GHAST"), CreatureSpawnEvent.SpawnReason.CUSTOM) instanceof LivingEntity g) || !g.isValid()) return false;
        var d = egg.getItemMeta().getPersistentDataContainer(); String hs = d.get(harness, PersistentDataType.STRING), nm = d.get(label, PersistentDataType.STRING);
        if (g instanceof org.bukkit.entity.Ageable a) a.setAdult();
        // binilince hiz bu ozelligin karesiyle artar: 2 kat hiz = ozellik x kok 2
        g.getAttribute(Attribute.FLYING_SPEED).addModifier(new AttributeModifier(new NamespacedKey(plugin, "pisan_ghast"), Math.sqrt(Math.max(.1, cfg("ghast-speed", 2))) - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        g.getEquipment().setItem(EquipmentSlot.BODY, new ItemStack(Util.mat(hs == null ? "PURPLE_HARNESS" : hs, Material.SADDLE)));
        g.setCustomName(nm != null ? nm : PisanCore.color("&d" + p.getName() + " &7• &dHızlı Ghast"));
        g.setRemoveWhenFarAway(false);
        plugin.ghasts().tame(g, p);
        p.sendMessage(pre() + "§dHızlı ghastın hazır! §7Sağ tıkla ve bin; önüne bakarak uçarsın, zıplama tuşu yükseltir. Eğilip sağ tıklarsan envanterine geri alırsın.");
        return true;
    }

    /** Sahibi egilip bos elle tiklayinca ghast yumurtaya doner; kosumunun rengi ve adi korunur. */
    void pocket(Player p, LivingEntity g) {
        if (plugin.combat() != null && plugin.combat().inCombat(p)) { p.sendMessage(pre() + "§cSavaştayken ghastını alamazsın."); return; }
        ItemStack h = g.getEquipment().getItem(EquipmentSlot.BODY);
        if (!h.getType().name().endsWith("_HARNESS")) { p.sendMessage(pre() + "§cÖnce koşumunu tak."); return; } // yoksa her alista bedava kosum cikardi
        if (p.getInventory().firstEmpty() < 0) { p.sendMessage(pre() + "§cEnvanterinde boş yer yok."); return; }
        ItemStack it = make(Gear.GHAST, Long.MAX_VALUE); ItemMeta m = it.getItemMeta();
        m.getPersistentDataContainer().set(harness, PersistentDataType.STRING, h.getType().name());
        if (g.getCustomName() != null) m.getPersistentDataContainer().set(label, PersistentDataType.STRING, g.getCustomName());
        it.setItemMeta(m);
        if (g.isLeashed()) { g.setLeashHolder(null); g.getWorld().dropItem(g.getLocation(), new ItemStack(Material.LEAD)); }
        for (Entity x : List.copyOf(g.getPassengers())) { // binenler duser, gorunmez koltuk silinir
            if (x instanceof Player r) { r.leaveVehicle(); if (r != p) r.sendMessage(pre() + "§f" + p.getName() + " §cghastını envanterine aldı, düşüyorsun!"); }
            else if (x instanceof LivingEntity) x.leaveVehicle(); else x.remove();
        }
        g.remove();
        p.getInventory().addItem(it);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, .8f);
        p.sendMessage(pre() + "§dGhastın envanterinde. §7Yere sağ tıklayınca tekrar çıkar.");
    }
    /** Yumurtayla canliya tiklama (yavru cikarma) ve firlatici da calismaz. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onGhastEgg(PlayerInteractEntityEvent e) { if (type(e.getPlayer().getInventory().getItem(e.getHand())) instanceof Gear g && beast(g)) e.setCancelled(true); }
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) { if (type(e.getItem()) instanceof Gear g && beast(g)) e.setCancelled(true); }

    // ======================= sure + giyilince =======================
    private void tick() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerInventory inv = p.getInventory();
            List<String> gone = new ArrayList<>(), soon = new ArrayList<>();
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack it = inv.getItem(i); Gear g = type(it);
                if (g == null) continue;
                long t = end(it);
                if (t <= now) { inv.setItem(i, null); gone.add(g.title); }
                else if (t - now <= 300_000 && t - now > 299_000) soon.add(g.title);
            }
            ItemStack c = p.getItemOnCursor(); Gear cg = type(c);
            if (cg != null && end(c) <= now) { p.setItemOnCursor(null); gone.add(cg.title); }
            if (!soon.isEmpty()) p.sendMessage(pre() + "§d" + String.join(", ", soon) + " §eiçin son 5 dakika! §7Uzatmak için §f/pisan");
            if (!gone.isEmpty()) { p.sendMessage(pre() + "§d" + String.join(", ", gone) + " §7süresi doldu. Tekrar almak için §f/pisan"); p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, .8f); }
            dress(p);
            if (p.isDead()) continue;
            if (live(inv.getHelmet()) == Gear.KASK) p.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 300, 0, true, false, true));
            if (live(inv.getLeggings()) == Gear.PANTOLON) p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 60, 0, true, false, true));
        }
    }

    private boolean full(Player p) { PlayerInventory i = p.getInventory(); return live(i.getHelmet()) == Gear.KASK && live(i.getChestplate()) == Gear.GOGUSLUK && live(i.getLeggings()) == Gear.PANTOLON && live(i.getBoots()) == Gear.BOT; }

    /** Set bonusu ve paketi olanlarin gordugu zirh. */
    private void dress(Player p) {
        AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
        boolean full = full(p), had = hp.getModifier(bonus) != null;
        if (full && !had) hp.addTransientModifier(new AttributeModifier(bonus, 4, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
        if (!full && had) hp.removeModifier(bonus);
        EnumMap<EquipmentSlot, Gear> m = shown.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(EquipmentSlot.class));
        for (Gear g : ARMOR) {
            boolean hat = g == Gear.KASK && plugin.cosmetics() != null && plugin.cosmetics().hatOn(p); // aksesuar sapkasi kaskin ustunde gorunur
            boolean want = live(p.getInventory().getItem(g.slot)) == g && !hat && !p.isDead();
            if (want && !m.containsKey(g.slot)) { m.put(g.slot, g); plugin.pack().look(p, g.slot, look(p.getInventory().getItem(g.slot).clone(), g)); }
            else if (!want && m.remove(g.slot) != null && !hat) plugin.pack().look(p, g.slot, null);
        }
    }

    private static ItemStack look(ItemStack it, Gear g) {
        ItemMeta m = it.getItemMeta();
        if (m instanceof ArmorMeta a) a.setTrim(null);
        EquippableComponent c = m.getEquippable();
        c.setSlot(g.slot);
        c.setModel(g == Gear.KASK ? null : new NamespacedKey("pisan", "pisan")); // kask: giyilen doku yerine 3B esya modeli
        m.setEquippable(c);
        it.setItemMeta(m);
        return it;
    }

    @EventHandler
    public void onArmor(com.destroystokyo.paper.event.player.PlayerArmorChangeEvent e) { Bukkit.getScheduler().runTask(plugin, () -> { if (e.getPlayer().isOnline()) dress(e.getPlayer()); }); }
    @EventHandler
    public void onQuit(PlayerQuitEvent e) { UUID id = e.getPlayer().getUniqueId(); shown.remove(id); long now = System.currentTimeMillis(); wave.values().removeIf(t -> t < now); shield.values().removeIf(t -> t < now); } // cikip girince bekleme suresi sifirlanmasin

    /** Set gucu: can %30'un altina inince kalkan. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p) || !full(p)) return;
        double max = p.getAttribute(Attribute.MAX_HEALTH).getValue(), left = p.getHealth() - e.getFinalDamage();
        long now = System.currentTimeMillis();
        if (left <= 0 || left > max * .3 || shield.getOrDefault(p.getUniqueId(), 0L) > now) return;
        shield.put(p.getUniqueId(), now + 90_000);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || p.isDead()) return;
            p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 200, 1)); p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 1));
            p.sendMessage(pre() + "§dAmetist Kalkanı §7seni korudu!");
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1.4f, .7f);
            for (int i = 0; i < 36; i++) { double a = i * Math.PI / 18; dust(p.getLocation().add(Math.cos(a) * 1.3, .3 + i % 6 * .35, Math.sin(a) * 1.3), 1.3f); }
        });
    }

    private static void dust(Location l, float size) { l.getWorld().spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(0xb05cf5), size)); }

    // ======================= kilic =======================
    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (e.getHand() != EquipmentSlot.HAND || !e.getAction().isRightClick() || p.getGameMode() == GameMode.SPECTATOR || live(e.getItem()) != Gear.KILIC || plugin.lobbyWorld(p.getWorld())) return;
        if (e.getClickedBlock() != null && e.getClickedBlock().getType().isInteractable() && !p.isSneaking()) return; // kapi, sandik...
        long now = System.currentTimeMillis(), t = wave.getOrDefault(p.getUniqueId(), 0L);
        if (t > now) { p.sendActionBar(PisanCore.color("&dAmetist Dalgası &8» &f" + (t - now + 999) / 1000 + " sn")); return; }
        wave.put(p.getUniqueId(), now + 8000);
        p.swingMainHand();
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1.5f, .8f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, .7f);
        Location at = p.getLocation().add(0, 1, 0); Vector dir = at.getDirection().setY(0);
        if (dir.lengthSquared() < .01) dir = new Vector(-Math.sin(Math.toRadians(at.getYaw())), 0, Math.cos(Math.toRadians(at.getYaw())));
        Vector d = dir.normalize(); Set<UUID> hit = new HashSet<>();
        for (int step = 0; step < 6; step++) { int r = step + 1; Bukkit.getScheduler().runTaskLater(plugin, () -> ring(p, at, d, r, hit), step); }
    }

    private void ring(Player p, Location at, Vector d, int r, Set<UUID> hit) {
        if (!p.isOnline() || !p.getWorld().equals(at.getWorld())) return;
        for (int a = -45; a <= 45; a += Math.max(6, 24 / r)) dust(at.clone().add(d.clone().rotateAroundY(Math.toRadians(a)).multiply(r)).subtract(0, .6, 0), 1.6f);
        for (Entity x : at.getWorld().getNearbyEntities(at, r + 1, 2.5, r + 1)) {
            if (!(x instanceof LivingEntity t) || x.equals(p) || !foe(t) || hit.contains(x.getUniqueId())) continue;
            Vector v = t.getLocation().toVector().subtract(at.toVector()).setY(0);
            if (v.length() > r + .8 || v.lengthSquared() > 1 && v.angle(d) > Math.toRadians(52) || !p.hasLineOfSight(t)) continue;
            hit.add(x.getUniqueId());
            double before = t.getHealth();
            t.damage(cfg("wave-damage", 8), p); // normal vurus olayi: dostluk, krallik ve guvenli bolge korumalari aynen isler
            if (!t.isDead() && t.getHealth() < before) t.setVelocity(d.clone().multiply(.9).setY(.35));
        }
    }
    private static boolean foe(LivingEntity t) {
        if (t instanceof Player q) return q.getGameMode() == GameMode.SURVIVAL;
        return t instanceof Enemy || t instanceof Mob m && m.getTarget() instanceof Player && !(t instanceof Tameable y && y.isTamed());
    }

    // ======================= yay =======================
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p) || live(e.getBow()) != Gear.YAY || !(e.getProjectile() instanceof AbstractArrow main)) return;
        trail(main);
        if (e.getForce() < .9f) return;
        for (int k : new int[]{-1, 1}) trail(p.launchProjectile(Arrow.class, main.getVelocity().rotateAroundY(Math.toRadians(7 * k)), a -> { a.setPickupStatus(AbstractArrow.PickupStatus.CREATIVE_ONLY); a.setCritical(main.isCritical()); }));
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_HIT, 1.2f, 1.4f);
    }
    private void trail(AbstractArrow a) {
        Bukkit.getScheduler().runTaskTimer(plugin, t -> { if (!a.isValid() || a.isInBlock() || a.getTicksLived() > 80) t.cancel(); else dust(a.getLocation(), 1f); }, 1L, 1L);
    }

    // ======================= balta, kurek, capa =======================
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer(); Gear g = live(p.getInventory().getItemInMainHand());
        if (g != Gear.BALTA && g != Gear.KUREK && g != Gear.CAPA || busy.contains(p.getUniqueId()) || p.getGameMode() != GameMode.SURVIVAL) return;
        Block b = e.getBlock();
        if (g == Gear.CAPA) {
            if (!ripe(b)) { if (Tag.CROPS.isTagged(b.getType()) && !p.isSneaking()) { e.setCancelled(true); p.sendActionBar(PisanCore.color("&7Bu ekin daha olgun değil. &8(Sökmek için SHIFT)")); } return; }
            replant(b);
        } else if (p.isSneaking()) return;
        List<Block> l = g == Gear.BALTA ? tree(b) : g == Gear.KUREK ? PickaxeManager.around(p, b, Tag.MINEABLE_SHOVEL) : crops(b);
        busy.add(p.getUniqueId());
        try { for (Block x : l) { if (g == Gear.CAPA) replant(x); p.breakBlock(x); } } finally { busy.remove(p.getUniqueId()); }
    }

    private static boolean ripe(Block b) { return (Tag.CROPS.isTagged(b.getType()) && b.getBlockData() instanceof Ageable || b.getType() == Material.NETHER_WART) && ((Ageable) b.getBlockData()).getAge() == ((Ageable) b.getBlockData()).getMaximumAge(); }
    private static List<Block> crops(Block b) {
        List<Block> l = new ArrayList<>();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if ((x != 0 || z != 0) && ripe(b.getRelative(x, 0, z))) l.add(b.getRelative(x, 0, z));
        return l;
    }
    /** Ekin gercekten kirildiysa bir sonraki tikte ayni ekini bastan eker. */
    private void replant(Block b) {
        Ageable d = (Ageable) b.getBlockData().clone(); d.setAge(0);
        Bukkit.getScheduler().runTask(plugin, () -> { if (b.getType().isAir() && b.canPlace(d)) b.setBlockData(d); });
    }

    /** Bagli kutukler; yalniz dogal yapragi olan agaclar (ahsap ev yikilmasin). */
    private List<Block> tree(Block b) {
        if (!Tag.LOGS.isTagged(b.getType()) || plugin.skills().isPlaced(b)) return List.of();
        Set<Block> seen = new LinkedHashSet<>(List.of(b)); Deque<Block> q = new ArrayDeque<>(seen); boolean leaf = false;
        while (!q.isEmpty() && seen.size() < 160) {
            Block c = q.poll();
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
                Block n = c.getRelative(x, y, z);
                if (n.getBlockData() instanceof Leaves v && !v.isPersistent() || Tag.WART_BLOCKS.isTagged(n.getType())) leaf = true;
                if (n.getType() == b.getType() && n.getY() >= b.getY() && Math.abs(n.getX() - b.getX()) <= 8 && Math.abs(n.getZ() - b.getZ()) <= 8 && !plugin.skills().isPlaced(n) && seen.add(n)) q.add(n);
            }
        }
        seen.remove(b);
        return leaf ? new ArrayList<>(seen) : List.of();
    }

    // ======================= sonsuz kazma kaybolmaz, esyalar baska seye cevrilemez =======================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        if (e.getKeepInventory() || e.getEntity().getWorld().getName().equals(DuelManager.WORLD)) return;
        for (Iterator<ItemStack> i = e.getDrops().iterator(); i.hasNext(); ) { ItemStack it = i.next(); if (type(it) == Gear.SONSUZ) { i.remove(); e.getItemsToKeep().add(it); } }
    }
    @EventHandler(ignoreCancelled = true)
    public void onItem(ItemSpawnEvent e) { if (type(e.getEntity().getItemStack()) == Gear.SONSUZ) { e.getEntity().setUnlimitedLifetime(true); e.getEntity().setInvulnerable(true); } }

    private boolean any(Inventory inv) { for (ItemStack i : inv.getContents()) if (type(i) != null) return true; return false; }
    @EventHandler public void onCraft(PrepareItemCraftEvent e) { for (ItemStack i : e.getInventory().getMatrix()) if (type(i) != null) { e.getInventory().setResult(null); return; } }
    @EventHandler public void onAnvil(PrepareAnvilEvent e) { if (any(e.getInventory())) e.setResult(null); }
    @EventHandler public void onSmith(PrepareSmithingEvent e) { if (any(e.getInventory())) e.setResult(null); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onGrind(InventoryClickEvent e) { if (e.getInventory() instanceof GrindstoneInventory g && e.getRawSlot() == 2 && any(g)) e.setCancelled(true); }

    // ======================= komut =======================
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length > 0 && a[0].equalsIgnoreCase("ver") && s.hasPermission("pisancore.admin")) {
            Player t = a.length > 2 ? Bukkit.getPlayerExact(a[1]) : null; Gear g = a.length > 2 ? Gear.of(a[2]) : null;
            if (t == null || g == null && !a[2].equalsIgnoreCase("set")) { s.sendMessage(pre() + "§7/pisan ver <oyuncu> <set|" + String.join("|", ids()) + ">"); return true; }
            for (Gear x : g == null ? ARMOR : List.of(g)) hand(t, make(x, minutes(x) > 0 ? System.currentTimeMillis() + minutes(x) * 60_000L : Long.MAX_VALUE), x);
            s.sendMessage(pre() + "§a" + t.getName() + ": " + (g == null ? "Pisan Zırh Seti" : g.title));
            return true;
        }
        if (s instanceof Player p) open(p); else s.sendMessage("Sadece oyuncular.");
        return true;
    }
    private static List<String> ids() { return Arrays.stream(Gear.values()).map(g -> g.id).toList(); }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (!s.hasPermission("pisancore.admin")) return List.of();
        List<String> l = new ArrayList<>();
        if (a.length == 1) l.add("ver"); else if (a.length == 2) return null; else if (a.length == 3) { l.add("set"); l.addAll(ids()); }
        l.removeIf(x -> !x.startsWith(a[a.length - 1].toLowerCase(Locale.ROOT)));
        return l;
    }
}
