package tr.pisan.strike;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/**
 * CS2 tarzi ekran gostergesi (kaynak paketindeki pisanstrike:hud yazi tipi):
 * aksiyon cubugunda solda can/zirh, sagda para/silah/mermi kutulari; olum akisi icin silah simgeleri.
 * Paket yuklu degilse ozel karakterler gorunmez, sayilar yine okunur.
 */
final class Hud {
   static final Key FONT = Key.key("pisanstrike", "hud");
   static final char HEALTH = '', ARMOR = '', ARMOR_HELMET = '', AMMO = '', MONEY = '', HEADSHOT = '',
      PISTOL = '', SMG = '', RIFLE = '', SNIPER = '', SHOTGUN = '', HEAVY = '', KNIFE = '',
      GRENADE = '', BOMB = '', SKULL = '', WALL = '', KIT = '';
   static final char PANEL_L = '', PANEL_R = '', PANEL_C = '';
   static final int W_L = 76, W_R = 136, W_C = 120, GAP = 110;
   static final TextColor ORANGE = TextColor.color(0xF0A040), DIM = TextColor.color(0x9AA3AE);

   private Hud() {}

   static Component icon(char c, TextColor col) {
      return Component.text(String.valueOf(c)).font(FONT).color(col);
   }

   /** n piksel yatay kaydirma (eksi: sola). */
   static Component space(int n) {
      StringBuilder b = new StringBuilder();
      int a = Math.abs(n);
      for (int i = 7; i >= 0; i--) {
         int v = 1 << i;
         while (a >= v) {
            b.append((char) ((n < 0 ? 0xf300 : 0xf310) + i));
            a -= v;
         }
      }
      return Component.text(b.toString()).font(FONT);
   }

   /** Varsayilan yazi tipinde yaklasik genislik (piksel). */
   static int width(String s, boolean bold) {
      int w = 0;
      for (char c : s.toCharArray()) {
         int cw = switch (c) {
            case 'i', '.', ',', ':', ';', '!', '|', '\'', 'ı' -> 2;
            case 'l', '`' -> 3;
            case 't', 'I', ' ', '(', ')', '[', ']', '{', '}', '*', '"' -> 4;
            case 'f', 'k', '<', '>' -> 5;
            default -> 6;
         };
         w += cw + (bold ? 1 : 0);
      }
      return w;
   }

   static int iconWidth(char c) {
      return switch (c) {
         case HEALTH, ARMOR, MONEY, HEADSHOT, SKULL -> 10;
         case ARMOR_HELMET, RIFLE, SNIPER, SHOTGUN, HEAVY -> 17;
         case AMMO, WALL -> 12;
         case PISTOL, KIT -> 11;
         case SMG, KNIFE -> 16;
         case GRENADE -> 9;
         case BOMB -> 13;
         default -> 10;
      };
   }

   /** Kutu: arka plan cizilir, geri kaydirilip ustune icerik yazilir, sonra kutu sonuna tamamlanir. */
   static Component panel(char bg, int w, Component content, int contentWidth) {
      int pad = Math.max(0, (w - contentWidth) / 2);
      return Component.text()
         .append(Component.text(String.valueOf(bg)).font(FONT).color(NamedTextColor.WHITE))
         .append(space(-(w + 1) + pad))
         .append(content)
         .append(space(Math.max(0, w - pad - contentWidth)))
         .build();
   }

   static Component bar(Game g, Game.PS ps, Weapon w, int[] ammo, boolean reloading, String site) {
      if (!ps.alive) {
         Component c = Component.text("İZLİYORSUN", DIM, TextDecoration.BOLD);
         return panel(PANEL_C, W_C, c, width("İZLİYORSUN", true));
      }

      int hp = (int) Math.ceil(ps.hp), ar = (int) ps.armor;
      TextColor hpc = hp > 50 ? NamedTextColor.WHITE : (hp > 20 ? NamedTextColor.YELLOW : NamedTextColor.RED);
      char ai = ps.helmet ? ARMOR_HELMET : ARMOR;
      TextComponent.Builder left = Component.text()
         .append(icon(HEALTH, TextColor.color(0xE8E8E8))).append(Component.text(" " + hp, hpc, TextDecoration.BOLD))
         .append(Component.text("  "))
         .append(icon(ai, TextColor.color(0x7FB2FF))).append(Component.text(" " + ar, NamedTextColor.WHITE, TextDecoration.BOLD));
      int lw = iconWidth(HEALTH) + width(" " + hp, true) + 8 + iconWidth(ai) + width(" " + ar, true);
      if (site != null) {
         left.append(Component.text(" " + site, ORANGE, TextDecoration.BOLD));
         lw += width(" " + site, true);
      }

      String money = g.unlimited ? "∞" : String.valueOf(ps.money);
      TextComponent.Builder right = Component.text()
         .append(icon(MONEY, TextColor.color(0x7CE07C))).append(Component.text(" " + money, TextColor.color(0x7CE07C), TextDecoration.BOLD));
      int rw = iconWidth(MONEY) + width(" " + money, true);
      if (w != null) {
         String name = "  " + w.name;
         right.append(Component.text(name, DIM));
         rw += width(name, false);
         if (w.gun() && ammo != null) {
            right.append(Component.text("  "));
            right.append(icon(AMMO, ORANGE));
            rw += 8 + iconWidth(AMMO);
            if (reloading) {
               right.append(Component.text(" ...", ORANGE, TextDecoration.BOLD));
               rw += width(" ...", true);
            } else {
               TextColor mc = ammo[0] == 0 ? NamedTextColor.RED : (ammo[0] <= w.mag / 4 ? NamedTextColor.YELLOW : NamedTextColor.WHITE);
               right.append(Component.text(" " + ammo[0], mc, TextDecoration.BOLD)).append(Component.text("/" + ammo[1], DIM));
               rw += width(" " + ammo[0], true) + width("/" + ammo[1], false);
            }
         }
      }

      int wl = Math.max(W_L, lw + 10), wr = Math.max(W_R, rw + 10);
      return Component.text()
         .append(panel(PANEL_L, W_L, left.build(), lw))
         .append(space(wl - W_L + GAP))
         .append(panel(PANEL_R, W_R, right.build(), rw))
         .append(space(wr - W_R))
         .build();
   }

   static char weaponIcon(Weapon w) {
      if (w == null) {
         return SKULL;
      }

      if (w.grenade()) {
         return GRENADE;
      }

      return switch (w.kind) {
         case PISTOL -> PISTOL;
         case SMG -> SMG;
         case RIFLE -> RIFLE;
         case SNIPER -> SNIPER;
         case SHOTGUN -> SHOTGUN;
         case HEAVY -> HEAVY;
         case KNIFE -> KNIFE;
         case BOMB -> BOMB;
         default -> SKULL;
      };
   }

   /** Olum akisi satiri: Oldren [silah simgesi] (duvar) (kafadan) Olen */
   static Component feed(String killer, TextColor kc, Weapon w, boolean wall, boolean head, String victim, TextColor vc) {
      TextComponent.Builder b = Component.text();
      if (killer != null) {
         b.append(Component.text(killer + " ", kc, TextDecoration.BOLD));
      }

      b.append(icon(weaponIcon(w), NamedTextColor.WHITE));
      if (wall) {
         b.append(Component.text(" ")).append(icon(WALL, DIM));
      }

      if (head) {
         b.append(Component.text(" ")).append(icon(HEADSHOT, NamedTextColor.RED));
      }

      return b.append(Component.text(" " + victim, vc, TextDecoration.BOLD)).build();
   }
}
