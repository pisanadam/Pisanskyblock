package com.pisan.core;

import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 3B kaynak paketi (pisanpack/). Paket zorunlu degildir: yuklemeyen oyuncu her seyi eski, normal haliyle gorur.
 * Paketi olana ozel gorunumler (robot minyon, dev, sapka...) kisiye ozel gonderilir; sunucudaki gercek esya/varlik degismez.
 */
public final class PackManager implements Listener, CommandExecutor, TabCompleter {

    record Model(int num, Material base, float scale) { }
    static final Map<String, Model> MODELS = new LinkedHashMap<>();
    private static final Map<String, String> GLYPHS = new HashMap<>();
    private static final UUID PACK_ID = UUID.fromString("7f1f0a52-3d50-4c0e-9d1a-0d3b5e2a9c11");

    private final PisanCore plugin;
    private final Set<UUID> loaded = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Map<UUID, Runnable> waiting = new HashMap<>();
    /** Sadece paketi olanlara gosterilen / sadece olmayanlara gosterilen varliklar. */
    private final Set<Entity> only3d = Collections.newSetFromMap(new WeakHashMap<>()), onlyFlat = Collections.newSetFromMap(new WeakHashMap<>());
    /** Paketi olanlarin gordugu sahte ekipman ve gorunmez gosterilen varliklar. */
    private final Map<UUID, Map<EquipmentSlot, ItemStack>> looks = new HashMap<>();
    private final Set<UUID> veiled = new HashSet<>();
    private String url = "", sha1 = "";

    public PackManager(PisanCore plugin) {
        this.plugin = plugin;
        lines("pack/modeller.txt", a -> MODELS.put(a[0], new Model(Integer.parseInt(a[1]), Material.matchMaterial(a[2]), Float.parseFloat(a[3]))));
        lines("pack/harfler.txt", a -> GLYPHS.put(a[0], String.valueOf((char) Integer.parseInt(a[1], 16))));
        lines("pack/paket.txt", a -> { url = a[0]; sha1 = a[1]; });
        Rig.load(this);
    }

    void lines(String res, java.util.function.Consumer<String[]> c) {
        try (var in = plugin.getResource(res)) {
            if (in == null) return;
            for (String l : new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList()) if (!l.isBlank()) c.accept(l.trim().split(" "));
        } catch (Exception ex) { plugin.getLogger().warning(res + ": " + ex); }
    }

    PisanCore plugin() { return plugin; }
    boolean enabled() { return plugin.getConfig().getBoolean("texture-pack.enabled", true) && !url().isEmpty(); }
    private String url() { String u = plugin.getConfig().getString("texture-pack.url", ""); return u == null || u.isEmpty() ? url : u; }
    private String sha() { String u = plugin.getConfig().getString("texture-pack.url", ""); return u == null || u.isEmpty() ? sha1 : plugin.getConfig().getString("texture-pack.sha1", ""); }

    public void start() { Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 20L, 10L); Bukkit.getScheduler().runTaskTimer(plugin, this::balls, 25L, 4L); }

    // ======================= gonderme =======================
    public boolean has(Player p) { return loaded.contains(p.getUniqueId()); }
    List<Player> viewers() { List<Player> l = new ArrayList<>(); for (Player p : Bukkit.getOnlinePlayers()) if (has(p)) l.add(p); return l; }

    void send(Player p) {
        if (!enabled()) return;
        String h = sha(); byte[] b = h != null && h.length() == 40 ? HexFormat.of().parseHex(h) : null;
        p.setResourcePack(PACK_ID, url(), b, net.kyori.adventure.text.Component.text(plugin.getConfig().getString("texture-pack.prompt",
                "3D eşyalar, minyonlar ve dev boss için Pisan 3D paketini yükle.")), false);
    }

    /** Paket sorusu cevaplaninca (en gec 20 sn sonra) calistirir: menu, soru ekranini kapatmasin. */
    void afterPrompt(Player p, Runnable r) {
        if (!enabled() || has(p)) { Bukkit.getScheduler().runTaskLater(plugin, r, 15L); return; }
        UUID id = p.getUniqueId();
        waiting.put(id, r);
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (waiting.remove(id, r)) r.run(); }, 400L);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        loaded.remove(p.getUniqueId());
        for (Entity x : List.copyOf(only3d)) if (x.isValid()) p.hideEntity(plugin, x);
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) send(p); }, 25L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) fixAll(p); }, 30L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { loaded.remove(e.getPlayer().getUniqueId()); waiting.remove(e.getPlayer().getUniqueId()); looks.remove(e.getPlayer().getUniqueId()); }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) { Bukkit.getScheduler().runTaskLater(plugin, () -> { if (e.getPlayer().isOnline()) fixAll(e.getPlayer()); }, 10L); }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent e) {
        if (!PACK_ID.equals(e.getID())) return;
        Player p = e.getPlayer();
        switch (e.getStatus()) {
            case ACCEPTED, DOWNLOADED -> { return; }
            case SUCCESSFULLY_LOADED -> ready(p);
            default -> {
                loaded.remove(p.getUniqueId());
                p.sendMessage(PisanCore.color(plugin.getConfig().getString("messages.prefix", "") + (e.getStatus() == PlayerResourcePackStatusEvent.Status.DECLINED
                        ? "&73D paket kapalı, her şey normal görünür. Açmak için &f/3d &7yaz." : "&c3D paket yüklenemedi. &7Tekrar denemek için &f/3d &7yaz.")));
            }
        }
        Runnable r = waiting.remove(p.getUniqueId());
        if (r != null) Bukkit.getScheduler().runTaskLater(plugin, () -> { if (p.isOnline()) r.run(); }, 5L);
    }

    private void ready(Player p) {
        loaded.add(p.getUniqueId());
        for (Entity x : List.copyOf(only3d)) if (x.isValid()) p.showEntity(plugin, x);
        for (Entity x : List.copyOf(onlyFlat)) if (x.isValid()) p.hideEntity(plugin, x);
        refresh();
    }

    void only3d(Entity e) { only3d.add(e); for (Player p : viewers()) p.showEntity(plugin, e); } // varlik visibleByDefault=false olmali
    void onlyFlat(Entity e) { onlyFlat.add(e); for (Player p : viewers()) p.hideEntity(plugin, e); }

    // ======================= modeller =======================
    static void model(ItemMeta m, String id) {
        Model x = MODELS.get(id);
        if (x == null || m == null) return;
        CustomModelDataComponent c = m.getCustomModelDataComponent();
        c.setStrings(List.of("pisan:" + id)); // 1.21.4+
        c.setFloats(List.of((float) x.num())); // eski surumler (ViaVersion)
        m.setCustomModelDataComponent(c);
    }

    static ItemStack model(ItemStack it, String id) { ItemMeta m = it.getItemMeta(); model(m, id); it.setItemMeta(m); return it; }
    static ItemStack item(String id) { Model x = MODELS.get(id); return model(new ItemStack(x == null ? Material.PAPER : x.base()), id); }
    static boolean exists(String id) { return MODELS.containsKey(id); }

    /** Menu ikonu: paketi olana 3B model, olmayana verilen normal esya. */
    ItemStack icon(Player p, ItemStack flat, String id) {
        if (!has(p) || !exists(id)) return flat;
        ItemStack it = new ItemStack(MODELS.get(id).base(), flat.getAmount());
        ItemMeta a = flat.getItemMeta(), m = it.getItemMeta();
        m.setDisplayName(a.getDisplayName()); m.setLore(a.getLore()); m.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        model(m, id);
        it.setItemMeta(m);
        return it;
    }

    private static final Map<String, String> NAMED = new HashMap<>();
    static {
        String[][] ad = {{"Kılıcı", "Kılıç", "kilic"}, {"Kazması", "Kazma", "kazma"}, {"Baltası", "Balta", "balta"}, {"Küreği", "Kürek", "kurek"}, {"Çapası", "Çapa", "capa"}};
        for (String[] a : ad) { NAMED.put("Usta " + a[0], "usta_" + a[2]); NAMED.put("Efsane " + a[0], "efsane_" + a[2]); NAMED.put("Kozmik " + a[1], "kozmik_" + a[2]); }
    }

    /** Eskiden verilmis kasa silahlari, anahtarlar, minyonlar ve Pisan Kazma da 3B olsun. Degistiyse true. */
    boolean fix(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return false;
        String id = null;
        ItemMeta m = it.getItemMeta();
        if (!m.getCustomModelDataComponent().getStrings().isEmpty()) return false;
        if (it.getType() == Material.HEART_OF_THE_SEA) {
            id = ball(m);
            if (id == null) return false;
            model(m, id);
            it.setItemMeta(m);
            return true;
        }
        String key = plugin.crates().keyId(it);
        if (key != null) id = "anahtar_" + key;
        else if (plugin.pickaxe() != null && plugin.pickaxe().is(it)) id = "pisan_kazma";
        else if (plugin.minions() != null && plugin.minions().itemType(it) != null) id = "ikon_minyon_" + plugin.minions().itemType(it);
        else if (m.hasDisplayName()) {
            String n = NAMED.get(ChatColor.stripColor(m.getDisplayName()));
            if (n != null && MODELS.containsKey(n) && MODELS.get(n).base() == it.getType()) id = n;
        }
        if (id == null || !exists(id)) return false;
        model(m, id);
        if (key != null) m.setEnchantmentGlintOverride(null); // yeni anahtarlarla ust uste gelsin
        it.setItemMeta(m);
        return true;
    }

    /** PisanAtTopu eklentisinin at tasima topu: bos ve dolu gorunumu. */
    private static final NamespacedKey BALL = new NamespacedKey("pisancore", "horse_ball");
    static boolean isBall(ItemStack it) { return it != null && it.getType() == Material.HEART_OF_THE_SEA && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(BALL); }
    private static String ball(ItemMeta m) {
        String v = m.getPersistentDataContainer().get(BALL, org.bukkit.persistence.PersistentDataType.STRING);
        String id = v == null ? null : v.equals("empty") ? "at_topu" : "at_topu_dolu";
        return id != null && exists(id) ? id : null;
    }

    /** Top her alinip birakildiginda o eklenti yeni bir esya yaratir; gorunumu burada geri takilir. */
    private void balls() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Inventory inv = p.getInventory();
            ItemStack[] all = inv.getContents();
            for (int i = 0; i < all.length; i++) if (all[i] != null && all[i].getType() == Material.HEART_OF_THE_SEA && fix(all[i])) {
                if (has(p)) { ItemMeta m = all[i].getItemMeta(); m.setEnchantmentGlintOverride(null); all[i].setItemMeta(m); } // parilti modelin renklerini bozuyor
                inv.setItem(i, all[i]);
            }
        }
    }

    void fixAll(Player p) {
        for (Inventory inv : List.of(p.getInventory(), p.getEnderChest()))
            for (int i = 0; i < inv.getSize(); i++) { ItemStack it = inv.getItem(i); if (fix(it)) inv.setItem(i, it); }
    }

    // ======================= harfler / menuler / sesler =======================
    String glyph(Player p, String name, String flat) { String g = GLYPHS.get(name); return g == null || !has(p) ? flat : "§f" + g; }

    /** Menu basligi: paketi olana arka plan resmi. */
    String title(Player p, String menu, String text) {
        String g = GLYPHS.get("menu_" + menu);
        return g == null || !has(p) ? PisanCore.color(text) : "§f\uf801" + g + "\uf802" + PisanCore.color("&f" + ChatColor.stripColor(PisanCore.color(text)));
    }

    /** Cevredeki oyunculara: paketi olana ozel ses, olmayana normal ses. */
    void sound(Location l, String own, Sound flat, float vol, float pitch) {
        double r = 16 * Math.max(1, vol);
        for (Player p : l.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(l) > r * r) continue;
            if (has(p)) p.playSound(l, "pisan:" + own, SoundCategory.PLAYERS, vol, pitch); else p.playSound(l, flat, SoundCategory.PLAYERS, vol, pitch);
        }
    }

    /** Sohbette rutbe rozeti: paketi olanlar mesaji rozetle, otekiler eskisi gibi gorur. (ModeSeparator'dan sonra kayitlidir.) */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent e) {
        List<Player> rich = new ArrayList<>();
        try { e.getRecipients().removeIf(r -> has(r) && rich.add(r)); } catch (UnsupportedOperationException ex) { return; }
        if (rich.isEmpty()) return;
        UUID id = e.getPlayer().getUniqueId();
        String fmt = e.getFormat(), pre = PisanCore.color(plugin.ranks().prefix(id)).replace("%", "%%"), g = GLYPHS.get("rutbe_" + plugin.ranks().rank(id).id());
        if (g != null) fmt = fmt.replace(pre, "§f" + g);
        KingdomManager.Kingdom k = plugin.kingdoms() == null ? null : plugin.kingdoms().of(id);
        if (k != null && k.king.equals(id) && plugin.store().mode(id).equals(InventoryManager.SMP)) fmt = fmt.replace("§f%1$s", "§f" + GLYPHS.get("etiket_kral") + " §f%1$s");
        String msg = String.format(fmt, e.getPlayer().getDisplayName(), e.getMessage());
        for (Player p : rich) p.sendMessage(msg);
    }

    // ======================= kisiye ozel gorunum =======================
    /** Paketi olanlar bu varligin yuvasinda sahte bir esya gorur; it null ise gercegi geri gelir. */
    void look(LivingEntity e, EquipmentSlot s, ItemStack it) {
        Map<EquipmentSlot, ItemStack> m = looks.computeIfAbsent(e.getUniqueId(), x -> new EnumMap<>(EquipmentSlot.class));
        if (it != null) m.put(s, it);
        else if (m.remove(s) != null) for (Player p : seers(e)) p.sendEquipmentChange(e, s, real(e, s));
        if (m.isEmpty()) looks.remove(e.getUniqueId()); else if (it != null) push(e);
    }

    private static ItemStack real(LivingEntity e, EquipmentSlot s) { ItemStack i = e.getEquipment() == null ? null : e.getEquipment().getItem(s); return i == null ? new ItemStack(Material.AIR) : i; }

    /** Paketi olanlar bu varligi gormez (yerine 3B model konur) ama ona vurup tiklayabilir. */
    void veil(LivingEntity e) { if (Flags.OK) { veiled.add(e.getUniqueId()); push(e); } }
    void forget(Entity e) { if (e != null) { veiled.remove(e.getUniqueId()); looks.remove(e.getUniqueId()); } }

    private List<Player> seers(LivingEntity e) {
        List<Player> l = new ArrayList<>();
        for (Player p : e.getTrackedBy()) if (has(p)) l.add(p);
        if (e instanceof Player p && has(p) && !l.contains(p) && p.getGameMode() != GameMode.CREATIVE) l.add(p); // yaratici modda istemci envanteri sunucuya yazar
        return l;
    }

    private void push(LivingEntity e) { for (Player p : seers(e)) push(p, e); }

    private void push(Player p, LivingEntity e) {
        if (!has(p)) return;
        Map<EquipmentSlot, ItemStack> m = looks.get(e.getUniqueId());
        if (m != null) p.sendEquipmentChange(e, m);
        if (veiled.contains(e.getUniqueId())) Flags.invisible(p, e);
    }

    private void refresh() {
        Set<UUID> all = new HashSet<>(looks.keySet());
        all.addAll(veiled);
        for (UUID id : all) if (Bukkit.getEntity(id) instanceof LivingEntity e && e.isValid()) push(e);
    }

    private void soon(LivingEntity e) {
        if (looks.containsKey(e.getUniqueId()) || veiled.contains(e.getUniqueId())) for (long t : new long[]{1, 3}) Bukkit.getScheduler().runTaskLater(plugin, () -> { if (e.isValid()) push(e); }, t);
    }

    @EventHandler
    public void onTrack(PlayerTrackEntityEvent e) {
        if (!(e.getEntity() instanceof LivingEntity le) || !has(e.getPlayer()) || !looks.containsKey(le.getUniqueId()) && !veiled.contains(le.getUniqueId())) return;
        for (long t : new long[]{0, 2}) Bukkit.getScheduler().runTaskLater(plugin, () -> { if (le.isValid() && e.getPlayer().isOnline()) push(e.getPlayer(), le); }, t);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent e) { if (e.getEntity() instanceof LivingEntity le) soon(le); } // zirh yipraninca sunucu gercek kaski yollar
    @EventHandler
    public void onArmor(com.destroystokyo.paper.event.player.PlayerArmorChangeEvent e) { soon(e.getPlayer()); }
    @EventHandler
    public void onClose(org.bukkit.event.inventory.InventoryCloseEvent e) { if (e.getPlayer() instanceof Player p) soon(p); }

    /** Tek oyuncuya "bu varlik gorunmez" bilgisi yollar (Bukkit'te karsiligi yok). Sunucu surumu degisip calismazsa 3B kilif kapanir, oyun bozulmaz. */
    private static final class Flags {
        static boolean OK;
        private static Object accessor;
        private static Method create, handle, send;
        private static Constructor<?> packet;
        private static Field connection;
        // sahte binici paketi
        private static Constructor<?> buf, riders;
        private static Method buffer, varInt, varInts;
        static boolean RIDE;
        static {
            try {
                Class<?> ent = Class.forName("net.minecraft.world.entity.Entity"), dv = Class.forName("net.minecraft.network.syncher.SynchedEntityData$DataValue");
                Field f = ent.getDeclaredField("DATA_SHARED_FLAGS_ID"); f.setAccessible(true); accessor = f.get(null);
                create = dv.getMethod("create", Class.forName("net.minecraft.network.syncher.EntityDataAccessor"), Object.class);
                packet = Class.forName("net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket").getConstructor(int.class, List.class);
                handle = Class.forName(Bukkit.getServer().getClass().getPackageName() + ".entity.CraftPlayer").getMethod("getHandle");
                connection = Class.forName("net.minecraft.server.level.ServerPlayer").getField("connection");
                send = connection.getType().getMethod("send", Class.forName("net.minecraft.network.protocol.Packet"));
                OK = true;
                Class<?> bb = Class.forName("net.minecraft.network.FriendlyByteBuf");
                buffer = Class.forName("io.netty.buffer.Unpooled").getMethod("buffer");
                buf = bb.getConstructor(Class.forName("io.netty.buffer.ByteBuf"));
                varInt = bb.getMethod("writeVarInt", int.class);
                varInts = bb.getMethod("writeVarIntArray", int[].class);
                riders = Class.forName("net.minecraft.network.protocol.game.ClientboundSetPassengersPacket").getDeclaredConstructor(bb);
                riders.setAccessible(true);
                RIDE = true;
            } catch (Throwable t) { Bukkit.getLogger().warning("[PisanCore] 3B kilif kapali: " + t); }
        }
        static void ride(Player p, int host, int[] ids) {
            if (!RIDE) return;
            try { Object b = buf.newInstance(buffer.invoke(null)); varInt.invoke(b, host); varInts.invoke(b, (Object) ids); send.invoke(connection.get(handle.invoke(p)), riders.newInstance(b)); }
            catch (Throwable t) { Bukkit.getLogger().warning("[PisanCore] 3B binici: " + t); RIDE = false; }
        }
        static void invisible(Player p, Entity e) {
            try { send.invoke(connection.get(handle.invoke(p)), packet.newInstance(e.getEntityId(), List.of(create.invoke(null, accessor, (byte) (0x20 | (e.isGlowing() ? 0x40 : 0)))))); }
            catch (Throwable t) { if (OK) Bukkit.getLogger().warning("[PisanCore] 3B kilif: " + t); OK = false; }
        }
    }
    static boolean canVeil() { return Flags.OK; }
    static boolean canGlue() { return Flags.RIDE; }

    /**
     * Gorselleri oyuncunun ustune yalniz istemcide bindirir. Sunucuda gercek yolcu olmaz: Paper, yolcusu olan
     * oyuncuyu dunyalar arasi isinlamaz ve bu butun isinlanma komutlarini bozardi.
     */
    void glue(Entity host, Collection<? extends Entity> riders) {
        int[] ids = riders.stream().mapToInt(Entity::getEntityId).toArray();
        for (Player v : viewers()) if (v.equals(host) || v.getWorld().equals(host.getWorld()) && v.canSee(host) && v.getLocation().distanceSquared(host.getLocation()) < 96 * 96) Flags.ride(v, host.getEntityId(), ids);
    }

    // ======================= komut: /3d =======================
    private static final class Show implements InventoryHolder { Inventory inv; @Override public Inventory getInventory() { return inv; } }

    @EventHandler
    public void onShow(org.bukkit.event.inventory.InventoryClickEvent e) { if (e.getInventory().getHolder() instanceof Show) e.setCancelled(true); }
    @EventHandler
    public void onShowDrag(org.bukkit.event.inventory.InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Show) e.setCancelled(true); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String pre = PisanCore.color(plugin.getConfig().getString("messages.prefix", ""));
        if (!(s instanceof Player p)) { s.sendMessage(pre + "3D paket: " + (enabled() ? url() : "kapalı") + ", yükleyen: " + viewers().stream().map(Player::getName).toList()); return true; }
        if (a.length > 0 && a[0].equalsIgnoreCase("goster") && p.hasPermission("pisancore.admin")) {
            Show h = new Show();
            h.inv = Bukkit.createInventory(h, 54, "3D: " + (a.length > 1 ? a[1] : ""));
            for (String id : MODELS.keySet()) if (a.length < 2 || id.startsWith(a[1])) { ItemStack it = item(id); ItemMeta m = it.getItemMeta(); m.setDisplayName(id); it.setItemMeta(m); if (!h.inv.addItem(it).isEmpty()) break; }
            p.openInventory(h.inv);
            return true;
        }
        if (!enabled()) { p.sendMessage(pre + "§73D paket şu an kapalı."); return true; }
        if (has(p)) { p.sendMessage(pre + "§a3D paket yüklü. §7Kapatmak için: Çok Oyunculu > sunucuyu Düzenle > Sunucu Kaynak Paketleri."); return true; }
        p.sendMessage(pre + "§e3D paket gönderiliyor... §7Soru gelmezse: Çok Oyunculu > sunucuyu Düzenle > Sunucu Kaynak Paketleri: §fAçık §7yapıp tekrar gir.");
        send(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) { return a.length == 1 && s.hasPermission("pisancore.admin") ? List.of("goster") : List.of(); }
}
