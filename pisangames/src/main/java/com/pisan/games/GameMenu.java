package com.pisan.games;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class GameMenu implements InventoryHolder {
    private final Map<Integer, String> slots = new HashMap<>();
    private Inventory inv;

    public static final String BACK = "__back";

    public static void open(PisanGames plugin, Player p) {
        GameMenu m = new GameMenu();
        m.inv = Bukkit.createInventory(m, 27, Component.text("Pisan Games", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD));
        m.fill();
        for (GameServer gs : plugin.topServers()) m.put(plugin, gs, gs.slot(), null);
        p.openInventory(m.inv);
    }

    /** Bir portalin alt menusu (or. Pisan PvP: Duello/FFA, Bed Wars, Sky Wars, Skyblock). */
    public static void openGroup(PisanGames plugin, Player p, GameServer parent) {
        GameMenu m = new GameMenu();
        m.inv = Bukkit.createInventory(m, 27, parent.displayName());
        m.fill();
        List<GameServer> list = new ArrayList<>();
        list.add(parent);
        list.addAll(plugin.children(parent.key()));
        int[] slots = switch (list.size()) {
            case 1 -> new int[]{13};
            case 2 -> new int[]{11, 15};
            case 3 -> new int[]{11, 13, 15};
            case 4 -> new int[]{10, 12, 14, 16};
            default -> new int[]{9, 10, 11, 12, 13, 14, 15, 16, 17};
        };
        for (int i = 0; i < list.size() && i < slots.length; i++)
            m.put(plugin, list.get(i), slots[i], i == 0 ? "" : null);
        m.inv.setItem(22, item(Material.ARROW, Component.text("« Geri", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false), List.of()));
        m.slots.put(22, BACK);
        p.openInventory(m.inv);
    }

    private void fill() {
        ItemStack filler = item(Material.BLACK_STAINED_GLASS_PANE, Component.text(" "), List.of());
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, filler);
    }

    private void put(PisanGames plugin, GameServer gs, int slot, String subtitle) {
        List<Component> lore = new ArrayList<>();
        if (subtitle != null && !subtitle.isEmpty()) lore.add(Component.text(subtitle, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
        for (Component c : gs.loreComponents()) lore.add(c.decoration(TextDecoration.ITALIC, false));
        lore.add(Component.empty());
        ExarotonClient.ServerInfo st = plugin.status(gs.key());
        if (st == null) lore.add(Component.text("Durum: ?", NamedTextColor.GRAY));
        else if (st.status() == ExarotonClient.ONLINE) {
            lore.add(Component.text("● Acik", NamedTextColor.GREEN).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("Oyuncu: " + st.players() + "/" + st.maxPlayers(), NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        } else lore.add(Component.text("● Uyuyor (tiklayinca acilir)", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
        lore.add(Component.empty());
        boolean hasKids = !plugin.children(gs.key()).isEmpty() && subtitle == null;
        lore.add(Component.text(hasKids ? "» Oyunları görmek icin tikla!" : "» Oynamak icin tikla!", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
        inv.setItem(slot, item(gs.icon(), gs.displayName().decoration(TextDecoration.ITALIC, false), lore));
        slots.put(slot, subtitle != null ? "=" + gs.key() : gs.key());
    }

    public String keyAt(int slot) { return slots.get(slot); }

    @Override public Inventory getInventory() { return inv; }

    static ItemStack item(Material mat, Component name, List<Component> lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(name);
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.values());
        it.setItemMeta(meta);
        return it;
    }
}
