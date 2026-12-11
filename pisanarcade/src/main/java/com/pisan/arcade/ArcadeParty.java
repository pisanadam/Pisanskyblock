package com.pisan.arcade;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/** Arcade partisi: davet, bot ekleme, zorluk ve birlikte özel oyun başlatma. */
final class ArcadeParty {
   static final int MAX_MEMBERS = 12;
   static final String[] SKILLS = {"§aKolay", "§eOrta", "§cZor"};

   static final class Party {
      UUID leader;
      final LinkedHashSet<UUID> members = new LinkedHashSet<>();
      int bots;
      int skill = 1;
   }

   private final Arcade arcade;
   private final Map<UUID, Party> byMember = new HashMap<>();
   private final Map<UUID, UUID> invites = new HashMap<>();
   private final Map<UUID, Long> inviteAt = new HashMap<>();

   ArcadeParty(Arcade arcade) {
      this.arcade = arcade;
   }

   Party of(UUID id) {
      return this.byMember.get(id);
   }

   private void tell(Player p, String msg) {
      p.sendMessage("§d§lParti §8» §7" + msg);
   }

   private void tellAll(Party party, String msg) {
      for (UUID id : party.members) {
         Player p = Bukkit.getPlayer(id);
         if (p != null) {
            this.tell(p, msg);
         }
      }
   }

   private Party create(Player leader) {
      Party party = new Party();
      party.leader = leader.getUniqueId();
      party.members.add(leader.getUniqueId());
      this.byMember.put(leader.getUniqueId(), party);
      return party;
   }

   private Party own(Player p) {
      Party party = this.of(p.getUniqueId());
      if (party == null) {
         party = this.create(p);
      }
      return party;
   }

   private boolean leaderCheck(Player p, Party party) {
      if (!party.leader.equals(p.getUniqueId())) {
         this.tell(p, "Bunu yalnız parti lideri yapabilir.");
         return false;
      }
      return true;
   }

   // ---------------------------------------------------------------- komut

   List<String> complete() {
      return Arrays.asList("davet", "kabul", "reddet", "ayril", "at", "dagit", "bot", "zorluk", "oyna", "liste");
   }

   void command(Player p, String[] args) {
      if (args.length == 0) {
         this.menu(p);
         return;
      }
      String sub = ArcadeMode.norm(args[0]);
      switch (sub) {
         case "davet", "invite", "ekle" -> {
            if (args.length < 2) {
               this.tell(p, "Kullanım: §f/parti davet <oyuncu>");
            } else {
               this.invite(p, Bukkit.getPlayerExact(args[1]));
            }
         }
         case "kabul", "accept", "katil" -> this.accept(p, args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : null);
         case "reddet", "deny" -> {
            this.invites.remove(p.getUniqueId());
            this.tell(p, "Davet reddedildi.");
         }
         case "ayril", "leave", "cik" -> this.leave(p);
         case "at", "kick" -> {
            Party party = this.of(p.getUniqueId());
            if (party != null && this.leaderCheck(p, party) && args.length >= 2) {
               Player t = Bukkit.getPlayerExact(args[1]);
               if (t != null && party.members.contains(t.getUniqueId()) && !t.equals(p)) {
                  this.remove(t.getUniqueId());
                  this.tell(t, "Partiden atıldın.");
                  this.tellAll(party, "§f" + t.getName() + " §7partiden atıldı.");
               }
            }
         }
         case "dagit", "disband" -> {
            Party party = this.of(p.getUniqueId());
            if (party != null && this.leaderCheck(p, party)) {
               this.tellAll(party, "Parti dağıtıldı.");
               for (UUID id : new ArrayList<>(party.members)) {
                  this.byMember.remove(id);
               }
            }
         }
         case "bot", "botlar" -> {
            Party party = this.own(p);
            if (!this.leaderCheck(p, party)) {
               return;
            }
            if (args.length >= 2) {
               String v = args[1];
               if (v.equals("+") || v.equalsIgnoreCase("ekle")) {
                  party.bots++;
               } else if (v.equals("-") || v.equalsIgnoreCase("sil")) {
                  party.bots--;
               } else {
                  try {
                     party.bots = Integer.parseInt(v);
                  } catch (NumberFormatException ignored) {
                  }
               }
            } else {
               party.bots++;
            }
            party.bots = Math.max(0, Math.min(15, party.bots));
            this.tellAll(party, "Partideki bot sayısı: §f" + party.bots + " §8(" + SKILLS[party.skill] + "§8)");
         }
         case "zorluk", "seviye" -> {
            Party party = this.own(p);
            if (this.leaderCheck(p, party)) {
               if (args.length >= 2) {
                  String v = ArcadeMode.norm(args[1]);
                  party.skill = v.startsWith("k") ? 0 : v.startsWith("z") || v.startsWith("h") ? 2 : 1;
               } else {
                  party.skill = (party.skill + 1) % 3;
               }
               this.tellAll(party, "Bot zorluğu: " + SKILLS[party.skill]);
            }
         }
         case "oyna", "play", "basla" -> {
            ArcadeMode m = args.length >= 2 ? ArcadeMode.parse(args[1]) : null;
            if (m == null) {
               this.arcade.menu(p);
            } else {
               Party party = this.own(p);
               if (this.leaderCheck(p, party)) {
                  this.start(p, m);
               }
            }
         }
         default -> this.list(p);
      }
   }

   private void list(Player p) {
      Party party = this.of(p.getUniqueId());
      if (party == null) {
         this.tell(p, "Partide değilsin. §f/parti davet <oyuncu> §7ya da §f/parti bot §7ile başla.");
         return;
      }
      List<String> names = new ArrayList<>();
      for (UUID id : party.members) {
         Player m = Bukkit.getPlayer(id);
         names.add((id.equals(party.leader) ? "§6★" : "§f") + (m == null ? "?" : m.getName()));
      }
      this.tell(p, "Üyeler: " + String.join("§7, ", names) + " §8• §7Bot: §f" + party.bots + " " + SKILLS[party.skill]);
   }

   void invite(Player p, Player t) {
      if (t == null || t.equals(p)) {
         this.tell(p, "Oyuncu bulunamadı.");
         return;
      }
      Party party = this.own(p);
      if (!this.leaderCheck(p, party)) {
         return;
      }
      if (party.members.size() >= MAX_MEMBERS) {
         this.tell(p, "Parti dolu.");
         return;
      }
      if (party.members.contains(t.getUniqueId())) {
         this.tell(p, t.getName() + " zaten partide.");
         return;
      }
      this.invites.put(t.getUniqueId(), p.getUniqueId());
      this.inviteAt.put(t.getUniqueId(), System.currentTimeMillis());
      this.tell(p, "§f" + t.getName() + " §7davet edildi.");
      this.tell(t, "§f" + p.getName() + " §7seni partisine davet etti! §a/parti kabul §7(60 sn)");
      t.sendMessage(net.kyori.adventure.text.Component.text("  [KABUL ET]", net.kyori.adventure.text.format.NamedTextColor.GREEN, net.kyori.adventure.text.format.TextDecoration.BOLD)
         .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/parti kabul " + p.getName()))
         .append(net.kyori.adventure.text.Component.text("   [REDDET]", net.kyori.adventure.text.format.NamedTextColor.RED, net.kyori.adventure.text.format.TextDecoration.BOLD)
            .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/parti reddet"))));
      t.playSound(t.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0F, 1.4F);
   }

   void accept(Player p, Player from) {
      UUID leader = this.invites.get(p.getUniqueId());
      Long at = this.inviteAt.get(p.getUniqueId());
      if (leader == null || at == null || System.currentTimeMillis() - at > 60000L || from != null && !from.getUniqueId().equals(leader)) {
         this.tell(p, "Geçerli bir davetin yok.");
         return;
      }
      Party party = this.of(leader);
      if (party == null || !party.leader.equals(leader)) {
         this.tell(p, "O parti artık yok.");
         return;
      }
      this.invites.remove(p.getUniqueId());
      if (this.of(p.getUniqueId()) != null) {
         this.leave(p);
      }
      party.members.add(p.getUniqueId());
      this.byMember.put(p.getUniqueId(), party);
      this.tellAll(party, "§f" + p.getName() + " §apartiye katıldı! §8(" + party.members.size() + " kişi)");
   }

   void leave(Player p) {
      Party party = this.of(p.getUniqueId());
      if (party == null) {
         this.tell(p, "Partide değilsin.");
         return;
      }
      this.remove(p.getUniqueId());
      this.tell(p, "Partiden ayrıldın.");
      this.tellAll(party, "§f" + p.getName() + " §7partiden ayrıldı.");
   }

   void remove(UUID id) {
      Party party = this.byMember.remove(id);
      if (party == null) {
         return;
      }
      party.members.remove(id);
      if (party.members.isEmpty()) {
         return;
      }
      if (party.leader.equals(id)) {
         party.leader = party.members.iterator().next();
         this.tellAll(party, "Yeni parti lideri: §f" + this.arcade.stats.name(party.leader));
      }
   }

   void quit(Player p) {
      this.invites.remove(p.getUniqueId());
      Party party = this.of(p.getUniqueId());
      if (party != null) {
         this.remove(p.getUniqueId());
         this.tellAll(party, "§f" + p.getName() + " §7oyundan çıktı ve partiden ayrıldı.");
      }
   }

   // ---------------------------------------------------------------- başlatma

   void playWithBots(Player p, ArcadeMode mode) {
      Party party = this.of(p.getUniqueId());
      if (party != null) {
         if (!party.leader.equals(p.getUniqueId())) {
            this.tell(p, "Oyunu parti lideri başlatır.");
            return;
         }
         if (party.bots == 0) {
            party.bots = Math.max(1, mode.botFill - party.members.size());
         }
         this.start(p, mode);
         return;
      }
      ArcadeGame cur = this.arcade.game(p.getUniqueId());
      if (cur != null && cur.state == ArcadeGame.State.LIVE && cur.alive.contains(p.getUniqueId())) {
         this.arcade.plugin.tell(p, "Oyun sürerken başka oyuna geçemezsin. Önce §b/leave");
         return;
      }
      this.arcade.startPrivate(List.of(p), mode, Math.max(1, mode.botFill - 1), 1);
   }

   void start(Player leader, ArcadeMode mode) {
      Party party = this.own(leader);
      List<Player> members = new ArrayList<>();
      for (UUID id : party.members) {
         Player m = Bukkit.getPlayer(id);
         if (m == null) {
            continue;
         }
         ArcadeGame cur = this.arcade.game(id);
         if (cur != null && cur.state == ArcadeGame.State.LIVE && cur.alive.contains(id)) {
            this.tell(m, "Parti yeni oyuna geçti; oyunun bitince §f/parti oyna §7ile katılabilirsin.");
            continue;
         }
         members.add(m);
      }
      if (members.isEmpty()) {
         return;
      }
      int bots = party.bots;
      if (mode.bots && members.size() + bots < mode.minPlayers) {
         bots = mode.minPlayers - members.size();
      }
      ArcadeGame g = this.arcade.startPrivate(members, mode, bots, party.skill);
      if (g != null) {
         this.tellAll(party, mode.display() + " §7başlıyor! §8(" + members.size() + " oyuncu" + (g.bots.isEmpty() ? "" : ", " + g.bots.size() + " bot") + ")");
      }
   }

   // ---------------------------------------------------------------- menü

   void menu(Player p) {
      Party party = this.of(p.getUniqueId());
      Arcade.Menu holder = new Arcade.Menu("party", null);
      Inventory inv = Bukkit.createInventory(holder, 45, "§8Parti & Botlar");
      holder.inventory = inv;
      ItemStack pane = Menus.item(Material.GRAY_STAINED_GLASS_PANE, " ");
      for (int i = 0; i < 45; i++) {
         inv.setItem(i, pane);
      }
      if (party == null) {
         inv.setItem(4, this.head(p, "§6★ " + p.getName(), "§7Henüz partin yok.", "§7Bot ekle ya da birini davet et."));
      } else {
         int i = 0;
         for (UUID id : party.members) {
            Player m = Bukkit.getPlayer(id);
            if (m != null && i < 9) {
               inv.setItem(i++, this.head(m, (id.equals(party.leader) ? "§6★ " : "§f") + m.getName(), id.equals(party.leader) ? "§7Parti lideri" : "§7Üye", party.leader.equals(p.getUniqueId()) && !id.equals(p.getUniqueId()) ? "§c▶ Sağ tık: partiden at" : ""));
            }
         }
      }
      int bots = party == null ? 0 : party.bots;
      int skill = party == null ? 1 : party.skill;
      inv.setItem(19, Menus.item(Material.RED_CONCRETE, "§c§l- BOT", "§7Bir bot çıkar"));
      ItemStack botItem = Menus.item(Material.ARMOR_STAND, "§b§lBOTLAR: §f" + bots, "§7Parti oyunlarına katılacak bot sayısı.", "§7Oyunda yer yoksa fazlası katılmaz.", "", "§7Sağ tıkla bir menüde botlarla oyna:", "§7sayı 0 ise mod kadar bot eklenir.");
      botItem.setAmount(Math.max(1, Math.min(64, bots)));
      inv.setItem(20, botItem);
      inv.setItem(21, Menus.item(Material.LIME_CONCRETE, "§a§l+ BOT", "§7Bir bot ekle"));
      inv.setItem(23, Menus.item(skill == 0 ? Material.WOODEN_SWORD : skill == 1 ? Material.IRON_SWORD : Material.DIAMOND_SWORD, "§e§lBOT ZORLUĞU: " + SKILLS[skill], "§7Tıkla: değiştir"));
      inv.setItem(25, Menus.item(Material.WRITABLE_BOOK, "§d§lDAVET ET", "§7Çevrim içi bir oyuncuyu davet et"));
      inv.setItem(31, Menus.item(Material.EMERALD, "§a§lOYUN SEÇ VE BAŞLAT", "§7Mini oyunlar menüsünden bir oyun seç;", "§7parti ve botlar birlikte özel oyuna girer."));
      inv.setItem(40, Menus.item(Material.BARRIER, party == null ? "§cKapat" : "§c§lPARTİDEN AYRIL", party == null ? "" : "§7Lider ayrılırsa liderlik devredilir"));
      p.openInventory(inv);
   }

   private ItemStack head(Player owner, String name, String... lore) {
      ItemStack item = Menus.item(Material.PLAYER_HEAD, name, lore);
      if (item.getItemMeta() instanceof SkullMeta meta) {
         meta.setOwningPlayer(owner);
         item.setItemMeta(meta);
      }
      return item;
   }

   private void inviteMenu(Player p) {
      Arcade.Menu holder = new Arcade.Menu("party:invite", null);
      Inventory inv = Bukkit.createInventory(holder, 54, "§8Davet et");
      holder.inventory = inv;
      int i = 0;
      for (Player o : Bukkit.getOnlinePlayers()) {
         if (o.equals(p) || i >= 53) {
            continue;
         }
         Party party = this.of(p.getUniqueId());
         if (party != null && party.members.contains(o.getUniqueId())) {
            continue;
         }
         inv.setItem(i++, this.head(o, "§f" + o.getName(), "§e▶ Tıkla: davet et"));
      }
      if (i == 0) {
         inv.setItem(22, Menus.item(Material.PAPER, "§7Davet edilecek kimse yok", "§7Bot ekleyerek oynayabilirsin!"));
      }
      inv.setItem(53, Menus.item(Material.ARROW, "§7Geri"));
      p.openInventory(inv);
   }

   void click(Player p, String kind, int slot, ClickType click) {
      p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6F, 1.2F);
      if (kind.equals("party:invite")) {
         if (slot == 53) {
            this.menu(p);
            return;
         }
         ItemStack it = p.getOpenInventory().getTopInventory().getItem(slot);
         if (it != null && it.getItemMeta() instanceof SkullMeta meta && meta.getOwningPlayer() != null) {
            Player t = Bukkit.getPlayer(meta.getOwningPlayer().getUniqueId());
            p.closeInventory();
            this.invite(p, t);
         }
         return;
      }
      Party party = this.of(p.getUniqueId());
      if (slot < 9 && party != null && click.isRightClick()) {
         int i = 0;
         for (UUID id : new ArrayList<>(party.members)) {
            if (i++ == slot && !id.equals(p.getUniqueId()) && party.leader.equals(p.getUniqueId())) {
               Player t = Bukkit.getPlayer(id);
               this.command(p, new String[]{"at", t == null ? "" : t.getName()});
            }
         }
         this.menu(p);
         return;
      }
      switch (slot) {
         case 19 -> {
            this.command(p, new String[]{"bot", "-"});
            this.menu(p);
         }
         case 21 -> {
            this.command(p, new String[]{"bot", "+"});
            this.menu(p);
         }
         case 23 -> {
            this.command(p, new String[]{"zorluk"});
            this.menu(p);
         }
         case 25 -> this.inviteMenu(p);
         case 31 -> {
            this.own(p);
            this.arcade.menu(p);
         }
         case 40 -> {
            p.closeInventory();
            if (party != null) {
               this.leave(p);
            }
         }
         default -> {
         }
      }
   }
}
