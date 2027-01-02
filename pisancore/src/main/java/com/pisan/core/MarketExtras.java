package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Market ana menusunun alt sirasinda ozel esya menulerine giden dugmeler (EconomyShopGUI'nin dosyalarina dokunmadan). */
public final class MarketExtras implements Listener {

    private record Tab(int slot, Material icon, String name, String command, String... lore) { }
    private static final List<Tab> TABS = List.of(
            new Tab(46, Material.AMETHYST_CLUSTER, "&d&lÖzel Eşyalar", "pisan", "&7Pisan zırhı, kılıcı, yayı, aletleri,", "&7Pisan Kazma, Hızlı Mutlu Ghast"),
            new Tab(47, Material.TRIPWIRE_HOOK, "&6&lKasalar", "kasa", "&7Usta, Efsane, Kozmik takımları", "&7ve çıkma ihtimalleri"),
            new Tab(48, Material.ARMOR_STAND, "&e&lMinyonlar", "minyon", "&7Senin için çalışan yardımcılar"),
            new Tab(49, Material.BONE, "&a&lEvcil Hayvanlar", "evcil", "&7Peşinden gelen dostlar"),
            new Tab(50, Material.ELYTRA, "&5&lAksesuarlar", "aksesuar", "&7Şapkalar, maskeler, kanatlar"),
            new Tab(51, Material.OAK_STAIRS, "&6&lMobilya", "mobilya", "&7Evin için 3B eşyalar"));

    private final PisanCore plugin;
    public MarketExtras(PisanCore plugin) { this.plugin = plugin; }

    private static boolean main(Inventory i) { return i.getSize() == 54 && i.getHolder(false) != null && i.getHolder(false).getClass().getName().equals("me.gypopo.economyshopgui.objects.MainMenu"); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (!main(e.getInventory())) return;
        for (Tab t : TABS) {
            List<String> l = new java.util.ArrayList<>(List.of(t.lore)); l.add(""); l.add("&eTıkla ve gör");
            e.getInventory().setItem(t.slot, Util.icon(t.icon, t.name, l));
        }
    }

    // PisanAtTopu kendi dugmesini ve onay ekranini Denizin Kalbi ile cizer; paketi olan oyuncuya topun kendisi gosterilir.
    private static boolean ball(ItemStack it) { return it != null && it.getType() == Material.HEART_OF_THE_SEA && it.hasItemMeta() && "At Taşıma Topu".equals(ChatColor.stripColor(it.getItemMeta().getDisplayName())); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBallMenu(InventoryOpenEvent e) {
        Inventory inv = e.getInventory();
        if (!(e.getPlayer() instanceof Player p) || !main(inv) && (inv.getHolder(false) == null || !inv.getHolder(false).getClass().getName().startsWith("com.pisan.ball."))) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.getOpenInventory().getTopInventory().equals(inv)) return;
            for (int i = 0; i < inv.getSize(); i++) if (ball(inv.getItem(i))) inv.setItem(i, plugin.pack().icon(p, inv.getItem(i), "at_topu"));
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent e) {
        if (!main(e.getInventory()) || !(e.getWhoClicked() instanceof Player p)) return;
        for (Tab t : TABS) if (t.slot == e.getRawSlot()) {
            e.setCancelled(true);
            Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline()) p.performCommand(t.command); });
            return;
        }
        if (e.getRawSlot() < e.getInventory().getSize() && ball(e.getCurrentItem())) { // gorunumu degistigi icin o eklenti kendi dugmesini tanimaz
            e.setCancelled(true);
            if (e.isLeftClick()) Bukkit.getScheduler().runTask(plugin, () -> { if (p.isOnline()) p.performCommand("attopu"); });
        }
    }
}
