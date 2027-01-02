package com.pisan.core;

import me.gypopo.economyshopgui.providers.priceModifiers.PriceModifier;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.lang.reflect.Method;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Skyblock ve SMP'de ayri dukkan fiyati (mod-fiyat.yml). Dukkan dosyalari tek kalir; her esyanin fiyati
 * oyuncunun bulundugu modun carpaniyla gosterilir, alinir ve satilir. /sat ve botlar da ayni tabloyu kullanir.
 */
public final class ModePrices implements Listener {
    private record Rule(Pattern item, double sky, double smp) {}

    private final PisanCore plugin;
    private final Map<Material, double[]> table = new EnumMap<>(Material.class);

    ModePrices(PisanCore plugin) { this.plugin = plugin; load(); }

    void load() {
        File f = new File(plugin.getDataFolder(), "mod-fiyat.yml");
        if (!f.exists()) plugin.saveResource("mod-fiyat.yml", false);
        List<Rule> rules = new ArrayList<>();
        for (Map<?, ?> r : YamlConfiguration.loadConfiguration(f).getMapList("kurallar")) try {
            rules.add(new Rule(Pattern.compile(String.valueOf(r.get("esya"))), num(r.get("skyblock")), num(r.get("smp"))));
        } catch (Exception e) { plugin.getLogger().warning("mod-fiyat.yml, '" + r.get("ad") + "' atlandi: " + e.getMessage()); }
        table.clear();
        for (Material m : Material.values()) {
            if (m.isLegacy() || !m.isItem()) continue;
            for (Rule r : rules) if (r.item.matcher(m.name()).matches()) { table.put(m, new double[]{r.sky, r.smp}); break; }
        }
    }
    private static double num(Object o) { return o instanceof Number n && n.doubleValue() > 0 ? n.doubleValue() : 1; }

    /** Esyanin o moddaki fiyat carpani. */
    public double of(String mode, Material m) {
        double[] v = table.get(m);
        return v == null ? 1 : v[InventoryManager.SMP.equals(mode) ? 1 : 0];
    }

    // ======================= EconomyShopGUI =======================
    /** Dukkanin kendi fiyat degistirici yuvasi: menudeki yazi, alis, satis ve /sellall hep buradan gecer. */
    private final class Mod extends PriceModifier {
        private final Material item;
        Mod(Material item) { this.item = item; }
        @Override public double modify(Player p, double price) {
            return p == null || price <= 0 ? price : price * of(plugin.store().mode(p.getUniqueId()), item);
        }
    }

    private Method sections, items, give, add;
    private final Set<Object> done = Collections.newSetFromMap(new WeakHashMap<>());

    @SuppressWarnings("unchecked")
    void hook() {
        Plugin es = Bukkit.getPluginManager().getPlugin("EconomyShopGUI");
        if (es == null || !es.isEnabled()) return;
        try {
            ClassLoader cl = es.getClass().getClassLoader();
            Class<?> item = Class.forName("me.gypopo.economyshopgui.objects.ShopItem", true, cl);
            sections = Class.forName("me.gypopo.economyshopgui.api.EconomyShopGUIHook", true, cl).getMethod("getSections");
            items = Class.forName("me.gypopo.economyshopgui.objects.shops.ShopSection", true, cl).getMethod("getShopItems");
            give = item.getMethod("getItemToGive");
            add = item.getMethod("addPriceModifier", Class.forName("me.gypopo.economyshopgui.providers.priceModifiers.PriceModifier", true, cl));
            // /sreload esyalari bastan kurar
            Class<? extends Event> ev = (Class<? extends Event>) Class.forName("me.gypopo.economyshopgui.api.events.ShopItemsLoadEvent", true, cl);
            Bukkit.getPluginManager().registerEvent(ev, this, EventPriority.MONITOR, (l, e) -> Bukkit.getScheduler().runTask(plugin, this::apply), plugin);
            apply();
        } catch (Throwable t) { plugin.getLogger().warning("Mod fiyatlari dukkana baglanamadi: " + t); }
    }

    private void apply() {
        int n = 0;
        try {
            for (Object sec : ((Map<?, ?>) sections.invoke(null)).values()) for (Object si : (Collection<?>) items.invoke(sec)) {
                if (si == null || done.contains(si)) continue;
                ItemStack it = (ItemStack) give.invoke(si);
                if (it == null || !table.containsKey(it.getType())) continue;
                add.invoke(si, new Mod(it.getType())); done.add(si); n++;
            }
        } catch (Throwable t) { plugin.getLogger().warning("Mod fiyatlari: " + t); return; }
        if (n > 0) plugin.getLogger().info("Mod fiyatlari: " + n + " dukkan esyasi Skyblock ve SMP'de ayri fiyatli.");
    }
}
