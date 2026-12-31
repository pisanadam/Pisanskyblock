package com.pisan.core;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.command.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Pisan Kazma (/pisankazma): bakilan yuzde 3x3 = 9 blogu birden kirar, suresi dolunca yok olur.
 * Kiralama ucreti oyuncunun bulundugu modun cuzdanindan alinir; suresi bitmeden tekrar almak sureyi uzatir.
 * Komsu bloklar oyuncu kirmis gibi kirilir: ada/krallik korumasi, gorev, skill, anahtar ve etkinlikler aynen isler.
 */
public final class PickaxeManager implements Listener, CommandExecutor, TabCompleter {

    private static final class Menu implements InventoryHolder { Inventory inv; @Override public Inventory getInventory() { return inv; } }

    private final PisanCore plugin;
    private final NamespacedKey until;
    private final Set<UUID> busy = new HashSet<>(); // komsu bloklar kirilirken olay tekrar buraya duser

    public PickaxeManager(PisanCore plugin) {
        this.plugin = plugin;
        this.until = new NamespacedKey(plugin, "pisan_kazma_bitis");
    }

    public void start() { Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L); }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private double price() { return plugin.getConfig().getDouble("pisan-kazma.price", 10000); }
    private long minutes() { return plugin.getConfig().getLong("pisan-kazma.minutes", 60); }

    /** Kazmanin bitis zamani (ms); Pisan Kazma degilse 0. */
    private long end(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return 0;
        Long t = it.getItemMeta().getPersistentDataContainer().get(until, PersistentDataType.LONG);
        return t == null ? 0 : t;
    }

    public boolean is(ItemStack it) { return end(it) > 0; }

    private void stamp(ItemStack it, long end) {
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(PisanCore.color("&d&lPisan Kazma"));
        m.setLore(List.of(PisanCore.color("&7Baktığın yüzde &f3x3 = 9 blok &7kırar."), PisanCore.color("&7Eğilirken (SHIFT) tek blok kırar."), "",
                PisanCore.color("&7Bitiş: &e" + DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(Util.TZ).format(Instant.ofEpochMilli(end)))));
        m.setUnbreakable(true);
        m.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        m.getPersistentDataContainer().set(until, PersistentDataType.LONG, end);
        PackManager.model(m, "pisan_kazma");
        it.setItemMeta(m);
    }

    /** Boss odulu: sifirdan bir Pisan Kazma (tam sure). */
    void give(Player p) {
        ItemStack it = new ItemStack(Material.NETHERITE_PICKAXE);
        it.addUnsafeEnchantment(Enchantment.EFFICIENCY, 5);
        stamp(it, System.currentTimeMillis() + minutes() * 60_000L);
        for (ItemStack x : p.getInventory().addItem(it).values()) p.getWorld().dropItem(p.getLocation(), x, d -> { d.setOwner(p.getUniqueId()); d.setUnlimitedLifetime(true); });
    }

    // ======================= satin alma =======================
    private void buy(Player p) {
        UUID id = p.getUniqueId();
        if (plugin.lobbyWorld(p.getWorld())) { p.sendMessage(pre() + "§cPisan Kazma'yı lobide alamazsın, önce adana ya da SMP'ye git."); return; }
        PlayerInventory inv = p.getInventory();
        int have = -1;
        for (int i = 0; i < inv.getSize(); i++) if (end(inv.getItem(i)) > System.currentTimeMillis()) { have = i; break; }
        if (have < 0 && inv.firstEmpty() < 0) { p.sendMessage(pre() + "§cEnvanterinde boş yer yok."); return; }
        if (!plugin.store().withdraw(id, price())) { p.sendMessage(pre() + "§cPisan Kazma §6" + PisanCore.fmt(price()) + " Coin§c. Sende §6" + PisanCore.fmt(Math.floor(plugin.store().get(id))) + " Coin §cvar."); return; }
        long add = minutes() * 60_000L;
        if (have >= 0) {
            ItemStack it = inv.getItem(have);
            stamp(it, end(it) + add);
            inv.setItem(have, it);
            p.sendMessage(pre() + "§aPisan Kazma'nın süresi §f" + minutes() + " dk §auzadı. §7(-" + PisanCore.fmt(price()) + " Coin)");
        } else {
            ItemStack it = new ItemStack(Material.NETHERITE_PICKAXE);
            it.addUnsafeEnchantment(Enchantment.EFFICIENCY, 5);
            stamp(it, System.currentTimeMillis() + add);
            inv.addItem(it);
            p.sendMessage(pre() + "§dPisan Kazma §asenin! §7Süre: §f" + minutes() + " dk §7(-" + PisanCore.fmt(price()) + " Coin)");
        }
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1f);
    }

    private void open(Player p) {
        Menu h = new Menu();
        h.inv = Bukkit.createInventory(h, 27, plugin.pack().title(p, "kazma", "&5Pisan Kazma"));
        h.inv.setItem(13, plugin.pack().icon(p, Util.icon(Material.NETHERITE_PICKAXE, "&d&lPisan Kazma", "&7Baktığın yüzde &f3x3 = 9 blok &7kırar.", "&7Eğilirken (SHIFT) tek blok kırar.", "",
                "&7Süre: &f" + minutes() + " dakika", "&7Ücret: &6" + PisanCore.fmt(price()) + " Coin", "&7Bakiyen: &6" + PisanCore.fmt(Math.floor(plugin.store().get(p.getUniqueId()))) + " Coin", "",
                "&eTıkla ve al", "&8Sende varsa süresi uzar."), "pisan_kazma"));
        p.openInventory(h.inv);
    }

    @EventHandler
    public void onMenu(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Menu)) return;
        e.setCancelled(true);
        if (e.getRawSlot() == 13 && e.getWhoClicked() instanceof Player p) { p.closeInventory(); buy(p); }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Menu) e.setCancelled(true); }

    // ======================= sure =======================
    private void tick() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlayerInventory inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
                long t = end(inv.getItem(i));
                if (t == 0) continue;
                if (t <= now) { inv.setItem(i, null); expired(p); }
                else if (t - now <= 300_000 && t - now > 299_000) p.sendMessage(pre() + "§dPisan Kazma §eiçin son 5 dakika! §7Uzatmak için §f/pisankazma");
            }
            long c = end(p.getItemOnCursor());
            if (c > 0 && c <= now) { p.setItemOnCursor(null); expired(p); }
            long hand = end(inv.getItemInMainHand());
            if (hand > now) p.sendActionBar(PisanCore.color("&dPisan Kazma &8» &f" + Util.time((hand - now) / 1000)));
        }
    }

    private void expired(Player p) {
        p.sendMessage(pre() + "§dPisan Kazma§7'nın süresi doldu. Tekrar almak için §f/pisankazma");
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 1f, 0.8f);
    }

    // ======================= 3x3 =======================
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        ItemStack tool = p.getInventory().getItemInMainHand();
        long t = end(tool);
        if (t == 0 || busy.contains(p.getUniqueId())) return;
        if (t <= System.currentTimeMillis()) { e.setCancelled(true); return; } // bir sonraki saniyede silinir
        Block mid = e.getBlock();
        if (p.isSneaking() || p.getGameMode() != GameMode.SURVIVAL || !Tag.MINEABLE_PICKAXE.isTagged(mid.getType())) return;
        BlockFace face = face(p, mid);
        float max = Math.max(5f, mid.getType().getHardness()); // tas kazarken obsidyen/kalinti gibi cok sert bloklar gitmesin
        busy.add(p.getUniqueId());
        try {
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                if (a == 0 && b == 0) continue;
                Block x = face.getModY() != 0 ? mid.getRelative(a, 0, b) : face.getModX() != 0 ? mid.getRelative(0, a, b) : mid.getRelative(a, b, 0);
                float h = x.getType().getHardness();
                if (h < 0 || h > max || !Tag.MINEABLE_PICKAXE.isTagged(x.getType()) || x.getState(false) instanceof TileState) continue; // firin, spawner, huni... kirilmaz
                p.breakBlock(x);
            }
        } finally { busy.remove(p.getUniqueId()); }
    }

    /** Oyuncunun kazdigi yuz: baktigi isinin bloga girdigi taraf, isin baska bloga carparsa bakis yonu. */
    private static BlockFace face(Player p, Block b) {
        RayTraceResult r = b.getBoundingBox().rayTrace(p.getEyeLocation().toVector(), p.getEyeLocation().getDirection(), 8);
        if (r != null && r.getHitBlockFace() != null) return r.getHitBlockFace();
        return Math.abs(p.getLocation().getPitch()) > 45 ? BlockFace.UP : p.getFacing();
    }

    // ======================= kazmayi baska esyaya cevirmeyi engelle =======================
    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) { for (ItemStack i : e.getInventory().getMatrix()) if (is(i)) { e.getInventory().setResult(null); return; } }
    @EventHandler
    public void onAnvil(PrepareAnvilEvent e) { for (ItemStack i : e.getInventory().getContents()) if (is(i)) { e.setResult(null); return; } }
    @EventHandler
    public void onSmith(PrepareSmithingEvent e) { for (ItemStack i : e.getInventory().getContents()) if (is(i)) { e.setResult(null); return; } }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onGrind(InventoryClickEvent e) {
        if (!(e.getInventory() instanceof GrindstoneInventory g) || e.getRawSlot() != 2) return;
        for (ItemStack i : g.getContents()) if (is(i)) { e.setCancelled(true); return; }
    }

    // ======================= komut =======================
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Sadece oyuncular."); return true; }
        if (a.length > 0 && (a[0].equalsIgnoreCase("al") || a[0].equalsIgnoreCase("satinal"))) buy(p); else open(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        return a.length == 1 && "al".startsWith(a[0].toLowerCase(Locale.ROOT)) ? List.of("al") : List.of();
    }
}
