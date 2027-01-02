package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.*;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/**
 * SMP sandik dukkani. Sandiga duvar tabelasi as:
 *   1. satir: [Sat] (oyunculara satar) veya [Al] (oyunculardan alir)
 *   2. satir: adet   3. satir: fiyat
 * Esya: sandiktaki ilk esya. Sahibi disinda kimse sandigi acamaz / kiramaz.
 */
public final class ChestShopManager implements Listener {

    private final PisanCore plugin;
    private final NamespacedKey OWNER, TYPE, PRICE, AMOUNT, ITEM;

    public ChestShopManager(PisanCore plugin) {
        this.plugin = plugin;
        OWNER = new NamespacedKey(plugin, "shop_owner");
        TYPE = new NamespacedKey(plugin, "shop_type");
        PRICE = new NamespacedKey(plugin, "shop_price");
        AMOUNT = new NamespacedKey(plugin, "shop_amount");
        ITEM = new NamespacedKey(plugin, "shop_item");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private boolean inSmp(Block b) { return plugin.smp() != null && plugin.smp().isSmp(b.getWorld()); }

    private record Shop(Sign sign, UUID owner, boolean sell, double price, int amount, ItemStack item, Container chest) { }

    private static boolean container(Block b) {
        Material m = b.getType();
        return m == Material.CHEST || m == Material.TRAPPED_CHEST || m == Material.BARREL;
    }

    private static Block attached(Block sign) {
        if (!(sign.getBlockData() instanceof WallSign ws)) return null;
        return sign.getRelative(ws.getFacing().getOppositeFace());
    }

    static boolean isShop(Sign s) { return s.getPersistentDataContainer().has(new NamespacedKey("pisancore", "shop_owner")); }

    private Shop shop(Block signBlock) {
        if (!(signBlock.getState() instanceof Sign s)) return null;
        PersistentDataContainer pdc = s.getPersistentDataContainer();
        String o = pdc.get(OWNER, PersistentDataType.STRING);
        if (o == null) return null;
        Block c = attached(signBlock);
        if (c == null || !container(c) || !(c.getState() instanceof Container ct)) return null;
        ItemStack it = Util.decode(pdc.get(ITEM, PersistentDataType.STRING));
        if (it == null) return null;
        return new Shop(s, UUID.fromString(o), "sell".equals(pdc.get(TYPE, PersistentDataType.STRING)),
                pdc.getOrDefault(PRICE, PersistentDataType.DOUBLE, 0.0), pdc.getOrDefault(AMOUNT, PersistentDataType.INTEGER, 1), it, ct);
    }

    /** Bu sandiga (cift sandik ise iki yarisina) bagli dukkan tabelalari. */
    private List<Shop> shopsOn(Block container) {
        List<Block> parts = new ArrayList<>(List.of(container));
        if (container.getState() instanceof Chest ch && ch.getInventory().getHolder() instanceof DoubleChest dc) {
            for (InventoryHolder h : new InventoryHolder[]{dc.getLeftSide(), dc.getRightSide()})
                if (h instanceof Chest c && !c.getBlock().equals(container)) parts.add(c.getBlock());
        }
        List<Shop> out = new ArrayList<>();
        for (Block part : parts) for (BlockFace f : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            Block s = part.getRelative(f);
            if (s.getBlockData() instanceof WallSign ws && ws.getFacing() == f) { Shop sh = shop(s); if (sh != null) out.add(sh); }
        }
        return out;
    }

    private boolean canManage(Player p, UUID owner) { return p.getUniqueId().equals(owner) || p.hasPermission("pisancore.admin"); }

    // ======================= kurulum =======================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSign(SignChangeEvent e) {
        String l0 = e.getLine(0) == null ? "" : org.bukkit.ChatColor.stripColor(e.getLine(0)).trim().toLowerCase(Locale.ROOT);
        boolean sell = l0.equals("[sat]") || l0.equals("[satis]") || l0.equals("[satış]") || l0.equals("[dukkan]") || l0.equals("[dükkan]");
        boolean buy = l0.equals("[al]") || l0.equals("[alis]") || l0.equals("[alış]");
        if (!sell && !buy) return;
        Player p = e.getPlayer();
        Block b = e.getBlock();
        if (!inSmp(b)) { p.sendMessage(pre() + "§cSandık dükkanı sadece SMP'de kurulabilir."); e.setCancelled(true); return; }
        Block c = attached(b);
        if (c == null || !container(c) || !(c.getState() instanceof Container ct)) { p.sendMessage(pre() + "§cTabelayı bir sandığın/varilin yüzüne as."); e.setCancelled(true); return; }
        for (Shop other : shopsOn(c)) if (!other.owner().equals(p.getUniqueId())) { p.sendMessage(pre() + "§cBu sandık başkasının dükkanı."); e.setCancelled(true); return; }
        int amount; double price;
        try {
            amount = Integer.parseInt(Objects.requireNonNull(e.getLine(1)).trim());
            price = Math.rint(Double.parseDouble(Objects.requireNonNull(e.getLine(2)).trim().replace(",", ".")) * 100) / 100;
        } catch (RuntimeException ex) { p.sendMessage(pre() + "§c2. satır: adet, 3. satır: fiyat olmalı. §7(ör: [Sat] / 16 / 500)"); e.setCancelled(true); return; }
        if (amount < 1 || amount > 64 * 27 || !(price >= 0.01 && price <= 1e9)) { p.sendMessage(pre() + "§cGeçersiz adet ya da fiyat."); e.setCancelled(true); return; }
        ItemStack tpl = null;
        for (ItemStack it : ct.getInventory().getContents()) if (it != null && !it.getType().isAir()) { tpl = it.clone(); break; }
        if (tpl == null) { p.sendMessage(pre() + "§cÖnce sandığa " + (sell ? "satacağın" : "alacağın") + " eşyadan bir tane koy."); e.setCancelled(true); return; }
        if (plugin.gear().special(tpl)) { p.sendMessage(pre() + "§cPisan eşyaları sadece pazarda satılır. §7(/ah sat <fiyat>)"); e.setCancelled(true); return; }
        tpl.setAmount(1);
        String name = Util.itemName(tpl);
        e.setLine(0, PisanCore.color(sell ? "&1&l[Satış]" : "&2&l[Alış]"));
        e.setLine(1, PisanCore.color("&0" + amount + "x " + (name.length() > 12 ? name.substring(0, 12) : name)));
        e.setLine(2, PisanCore.color("&6" + PisanCore.fmt(price) + " Coin"));
        e.setLine(3, PisanCore.color("&8" + p.getName()));
        final ItemStack template = tpl; final int fa = amount; final double fp = price;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!(b.getState() instanceof Sign s)) return;
            PersistentDataContainer pdc = s.getPersistentDataContainer();
            pdc.set(OWNER, PersistentDataType.STRING, p.getUniqueId().toString());
            pdc.set(TYPE, PersistentDataType.STRING, sell ? "sell" : "buy");
            pdc.set(PRICE, PersistentDataType.DOUBLE, fp);
            pdc.set(AMOUNT, PersistentDataType.INTEGER, fa);
            pdc.set(ITEM, PersistentDataType.STRING, Util.encode(template));
            s.setWaxed(true);
            s.update(true, false);
        });
        p.sendMessage(pre() + "§aDükkan kuruldu: §f" + amount + "x " + name + " §7" + (sell ? "satış" : "alış") + " §6" + PisanCore.fmt(price) + " Coin");
    }

    // ======================= alisveris =======================
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null || e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) return;
        Block b = e.getClickedBlock();
        Player p = e.getPlayer();
        if (container(b)) {
            List<Shop> l = shopsOn(b);
            if (!l.isEmpty() && !canManage(p, l.get(0).owner())) {
                e.setCancelled(true);
                p.sendMessage(pre() + "§7Bu bir dükkan. Almak/satmak için §etabelaya §7sağ tıkla.");
            }
            return;
        }
        Shop s = shop(b);
        if (s == null) return;
        e.setCancelled(true);
        if (s.owner().equals(p.getUniqueId())) {
            p.sendMessage(pre() + "§7Senin dükkanın. Stok: §f" + count(s.chest().getInventory(), s.item()) + " §7adet " + Util.itemName(s.item()));
            return;
        }
        if (plugin.gear().special(s.item())) { p.sendMessage(pre() + "§cPisan eşyaları artık sadece pazarda satılır. §7(/ah)"); return; }
        if (s.sell()) buyFromShop(p, s); else sellToShop(p, s);
    }

    private static int count(Inventory inv, ItemStack tpl) {
        int n = 0;
        for (ItemStack it : inv.getContents()) if (it != null && it.isSimilar(tpl)) n += it.getAmount();
        return n;
    }

    private static boolean fits(Inventory inv, ItemStack tpl, int amount) {
        int space = 0;
        ItemStack[] cont = inv instanceof org.bukkit.inventory.PlayerInventory pi ? pi.getStorageContents() : inv.getContents();
        for (ItemStack it : cont) {
            if (it == null || it.getType().isAir()) space += tpl.getMaxStackSize();
            else if (it.isSimilar(tpl)) space += tpl.getMaxStackSize() - it.getAmount();
            if (space >= amount) return true;
        }
        return false;
    }

    private static void remove(Inventory inv, ItemStack tpl, int amount) {
        ItemStack r = tpl.clone(); r.setAmount(amount);
        inv.removeItem(r);
    }

    private static void add(Inventory inv, ItemStack tpl, int amount) {
        int left = amount;
        while (left > 0) {
            ItemStack x = tpl.clone();
            x.setAmount(Math.min(left, tpl.getMaxStackSize()));
            left -= x.getAmount();
            inv.addItem(x);
        }
    }

    /** Oyuncu dukkandan satin alir. */
    private void buyFromShop(Player p, Shop s) {
        Inventory chest = s.chest().getInventory();
        String name = s.amount() + "x " + Util.itemName(s.item());
        if (count(chest, s.item()) < s.amount()) { p.sendMessage(pre() + "§cDükkanın stoğu bitmiş."); notifyOwner(s, "§cDükkanında §f" + Util.itemName(s.item()) + " §cstoğu bitti!"); return; }
        if (!fits(p.getInventory(), s.item(), s.amount())) { p.sendMessage(pre() + "§cEnvanterinde yer yok."); return; }
        if (!plugin.store().withdraw(p.getUniqueId(), InventoryManager.SMP, s.price())) { p.sendMessage(pre() + "§cYeterli Coin yok. §7(" + PisanCore.fmt(s.price()) + ")"); return; }
        remove(chest, s.item(), s.amount());
        add(p.getInventory(), s.item(), s.amount());
        plugin.store().deposit(s.owner(), InventoryManager.SMP, s.price());
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.2f);
        p.sendMessage(pre() + "§a" + name + " satın alındı. §7(-" + PisanCore.fmt(s.price()) + " Coin)");
        notifyOwner(s, "§6" + p.getName() + " §edükkanından §f" + name + " §ealdı. §a+" + PisanCore.fmt(s.price()) + " Coin");
    }

    /** Oyuncu dukkana satar. */
    private void sellToShop(Player p, Shop s) {
        Inventory chest = s.chest().getInventory();
        String name = s.amount() + "x " + Util.itemName(s.item());
        if (count(p.getInventory(), s.item()) < s.amount()) { p.sendMessage(pre() + "§cÜzerinde " + name + " yok."); return; }
        if (!fits(chest, s.item(), s.amount())) { p.sendMessage(pre() + "§cDükkanın sandığı dolu."); return; }
        if (!plugin.store().withdraw(s.owner(), InventoryManager.SMP, s.price())) { p.sendMessage(pre() + "§cDükkan sahibinin parası yetmiyor."); return; }
        remove(p.getInventory(), s.item(), s.amount());
        add(chest, s.item(), s.amount());
        plugin.store().deposit(p.getUniqueId(), InventoryManager.SMP, s.price());
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, 1.2f);
        p.sendMessage(pre() + "§a" + name + " satıldı. §6+" + PisanCore.fmt(s.price()) + " Coin");
        notifyOwner(s, "§6" + p.getName() + " §edükkanına §f" + name + " §esattı. §c-" + PisanCore.fmt(s.price()) + " Coin");
    }

    private void notifyOwner(Shop s, String msg) {
        Player o = plugin.in(InventoryManager.SMP, s.owner());
        if (o != null) o.sendMessage(pre() + msg);
    }

    // ======================= koruma =======================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        Player p = e.getPlayer();
        UUID owner = null;
        Shop s = shop(b);
        if (s != null) owner = s.owner();
        else if (container(b)) { List<Shop> l = shopsOn(b); if (!l.isEmpty()) owner = l.get(0).owner(); }
        if (owner == null) {
            // sandiga bagli tabelalari tutan blok kirilirsa tabela duser: tabela tasiyan blogu da koru
            for (BlockFace f : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
                Block sb = b.getRelative(f);
                if (sb.getBlockData() instanceof WallSign ws && ws.getFacing() == f && shop(sb) != null) { owner = shop(sb).owner(); break; }
            }
        }
        if (owner != null && !canManage(p, owner)) { e.setCancelled(true); p.sendMessage(pre() + "§cBu dükkan " + plugin.store().name(owner) + " oyuncusuna ait."); }
    }

    private boolean isShopBlock(Block b) {
        if (shop(b) != null) return true;
        return container(b) && !shopsOn(b).isEmpty();
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) { e.blockList().removeIf(this::isShopBlock); }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) { e.blockList().removeIf(this::isShopBlock); }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) { if (isShopBlock(e.getBlock())) e.setCancelled(true); }

    // huniler dukkan sandigindan esya cekemesin
    @EventHandler(ignoreCancelled = true)
    public void onHopper(InventoryMoveItemEvent e) {
        if (e.getSource().getLocation() == null) return;
        Block b = e.getSource().getLocation().getBlock();
        if (container(b) && inSmp(b) && !shopsOn(b).isEmpty()) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonExtendEvent e) { for (Block b : e.getBlocks()) if (isShopBlock(b)) { e.setCancelled(true); return; } }
}
