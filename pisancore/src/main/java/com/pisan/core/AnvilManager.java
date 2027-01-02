package com.pisan.core;

import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.view.AnvilView;

import java.util.Map;

/**
 * Ors: ayni seviyeden iki buyu birlesince bir ust seviye olur, oyunun kendi siniri yerine 10'a kadar (config: anvil.max-level).
 * Tek seviyelik buyuler (Onarma, Sonsuzluk, lanetler...) oldugu gibi kalir. "Cok pahali" siniri yoktur, ucret en cok 39 seviyedir.
 */
public final class AnvilManager implements Listener {

    private static final int TOP_COST = 39; // istemci 40 ve ustunu "Cok Pahali" diye yazar

    private final PisanCore plugin;
    public AnvilManager(PisanCore plugin) { this.plugin = plugin; }

    private int cap(Enchantment en) {
        int max = plugin.getConfig().getInt("anvil.max-level", 10);
        // Hizli Sarj 5'te bekleme sifirlanir, ustunde arbalet hic atamaz
        return en.equals(Enchantment.QUICK_CHARGE) ? Math.min(max, 5) : max;
    }

    @EventHandler
    public void onOpen(InventoryOpenEvent e) { if (e.getView() instanceof AnvilView v) v.setMaximumRepairCost(Integer.MAX_VALUE); }

    private static Map<Enchantment, Integer> of(ItemMeta m) { return m instanceof EnchantmentStorageMeta b ? b.getStoredEnchants() : m.getEnchants(); }

    @EventHandler
    public void onPrepare(PrepareAnvilEvent e) {
        ItemStack a = e.getInventory().getItem(0), b = e.getInventory().getItem(1), out = e.getResult();
        AnvilView v = e.getView();
        if (v.getRepairCost() > TOP_COST) v.setRepairCost(TOP_COST);
        if (a == null || b == null || out == null || out.getType().isAir() || !b.hasItemMeta()) return;
        Map<Enchantment, Integer> left = of(a.getItemMeta()), right = of(b.getItemMeta());
        ItemMeta m = out.getItemMeta(); boolean changed = false;
        for (Map.Entry<Enchantment, Integer> x : right.entrySet()) {
            Enchantment en = x.getKey(); int l = left.getOrDefault(en, 0), r = x.getValue(), now = of(m).getOrDefault(en, 0);
            if (now == 0 || en.getMaxLevel() <= 1) continue; // oyun uygun gormedi (baska buyuyle catisiyor) ya da tek seviyelik
            int to = Math.max(Math.max(l, r), Math.min(cap(en), l == r ? l + 1 : 0));
            if (to == now) continue;
            if (m instanceof EnchantmentStorageMeta s) s.addStoredEnchant(en, to, true); else m.addEnchant(en, to, true);
            changed = true;
        }
        if (changed) { out.setItemMeta(m); e.setResult(out); }
    }
}
