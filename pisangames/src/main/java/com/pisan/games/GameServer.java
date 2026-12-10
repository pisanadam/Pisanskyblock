package com.pisan.games;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;

import java.util.List;

public record GameServer(String key, String id, String name, Material icon, int slot, List<String> lore,
                         /** Bu sunucunun calismasi icin acik olmasi gereken arka sunucular (or. proxy'nin backendleri). */
                         List<String> requires,
                         /** Bos degilse: Arcade sunucusunda acilacak mini oyun (pisan:arcade cerezi, or. "bedwars"). */
                         String arcade,
                         /** Bos degilse: lobide ayri portal yok, bu anahtarli portalin alt menusunde cikar (or. "pvp"). */
                         String group,
                         /** Lobideki yon tabelasinin alt satirlari (bos ise lore'un ilk satiri). */
                         List<String> sign) {
    private static final LegacyComponentSerializer L = LegacyComponentSerializer.legacyAmpersand();
    public Component displayName() { return L.deserialize(name); }
    public String plainName() { return name.replaceAll("&[0-9a-fk-orA-FK-OR]", ""); }
    public boolean grouped() { return group != null && !group.isEmpty(); }
    public List<Component> signComponents() {
        List<String> src = sign.isEmpty() ? lore.stream().limit(1).toList() : sign;
        return src.stream().map(x -> (Component) L.deserialize(x)).toList();
    }
    public List<Component> loreComponents() { return lore.stream().map(s -> (Component) L.deserialize(s)).toList(); }
}
