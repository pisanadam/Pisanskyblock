package dev.nexuspvp;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Takimli PvP siralari (2v2 - 5v5). Herkes tek basina ya da partisiyle bir siraya girer; sira dolunca
 * gruplar bolunmeden iki takima ayrilir ve NexusPvP'nin parti savasi ("split") baslatilir.
 * Ayni kaynak hem modern (Paper 26) hem legacy (1.8.8) NexusPvP'ye derlenir: yalniz iki surumde de olan API.
 */
final class TeamQueues implements Listener {
   static final int[] SIZES = {2, 3, 4, 5};
   static TeamQueues INSTANCE;

   private final NexusPlugin plugin;
   private final Map<String, Queue> queues = new LinkedHashMap<String, Queue>();
   private final Map<UUID, Queue> byPlayer = new HashMap<UUID, Queue>();
   private final Map<String, Long> announced = new HashMap<String, Long>();
   private Field partiesField;

   TeamQueues(NexusPlugin plugin) {
      this.plugin = plugin;
      INSTANCE = this;
   }

   void enable() {
      Bukkit.getPluginManager().registerEvents(this, this.plugin);
      Arcade.EXTRA_LORE = p -> this.summary();
      Arcade.EXTRA_OPEN = p -> this.open(p);
      Bukkit.getScheduler().runTaskTimer(this.plugin, new Runnable() {
         public void run() {
            TeamQueues.this.tick();
         }
      }, 40L, 40L);
   }

   // ------------------------------------------------------------ veri

   static final class Entry {
      final UUID leader;
      final List<UUID> members;
      final boolean party;

      Entry(UUID leader, List<UUID> members, boolean party) {
         this.leader = leader;
         this.members = members;
         this.party = party;
      }
   }

   static final class Queue {
      final String kit;
      final int size;
      final List<Entry> entries = new ArrayList<Entry>();

      Queue(String kit, int size) {
         this.kit = kit;
         this.size = size;
      }

      int waiting() {
         int n = 0;
         for (Entry e : this.entries) {
            n += e.members.size();
         }
         return n;
      }
   }

   private PartyManager parties() {
      try {
         if (this.partiesField == null) {
            this.partiesField = NexusPlugin.class.getDeclaredField("parties");
            this.partiesField.setAccessible(true);
         }
         return (PartyManager)this.partiesField.get(this.plugin);
      } catch (Exception e) {
         return null;
      }
   }

   private KitRegistry kits() {
      return this.plugin.kitRegistry();
   }

   List<String> kitIds() {
      List<String> out = new ArrayList<String>();
      PartyManager pm = this.parties();
      if (pm == null) {
         return out;
      }
      for (String id : this.kits().menuIds()) {
         if (pm.battles.canUse(id, "split") && out.size() < 21) {
            out.add(id);
         }
      }
      // sword / klasik basa
      for (String first : new String[]{"classic", "sword"}) {
         if (out.remove(first)) {
            out.add(0, first);
         }
      }
      return out;
   }

   private Queue queue(String kit, int size) {
      String key = kit + ":" + size;
      Queue q = this.queues.get(key);
      if (q == null) {
         q = new Queue(kit, size);
         this.queues.put(key, q);
      }
      return q;
   }

   List<Queue> active() {
      List<Queue> out = new ArrayList<Queue>();
      for (Queue q : this.queues.values()) {
         if (!q.entries.isEmpty()) {
            out.add(q);
         }
      }
      return out;
   }

   boolean queued(UUID id) {
      return this.byPlayer.containsKey(id);
   }

   private String kitName(String kit) {
      try {
         return this.kits().displayName(kit);
      } catch (RuntimeException e) {
         return kit;
      }
   }

   String label(Queue q) {
      return "§f" + this.kitName(q.kit) + " §e" + q.size + "v" + q.size;
   }

   private String name(UUID id) {
      Player p = Bukkit.getPlayer(id);
      return p == null ? "?" : p.getName();
   }

   // ------------------------------------------------------------ katilma / ayrilma

   void join(Player p, String kit, int size) {
      UUID id = p.getUniqueId();
      Queue q = this.queue(kit, size);
      if (this.byPlayer.get(id) == q) {
         this.leave(id, true);
         return;
      }
      PartyManager pm = this.parties();
      PartyRegistry.Party party = pm == null ? null : pm.registry.get(id);
      List<UUID> members = new ArrayList<UUID>();
      boolean isParty = party != null && party.members.size() > 1;
      if (isParty) {
         if (!party.leader.equals(id)) {
            this.plugin.tell(p, "§cPartinle sıraya yalnız parti lideri girebilir.");
            return;
         }
         members.addAll(party.members);
      } else {
         members.add(id);
      }
      if (members.size() > size) {
         this.plugin.tell(p, "§cPartin " + size + "v" + size + " için fazla kalabalık (" + members.size() + " kişi).");
         return;
      }
      for (UUID m : members) {
         Player mp = Bukkit.getPlayer(m);
         if (mp == null || !this.ready(mp, true)) {
            this.plugin.tell(p, "§c" + this.name(m) + " şu an hazır değil (maçta, sırada ya da oyunda).");
            return;
         }
      }
      for (UUID m : members) {
         this.leave(m, false);
      }
      q.entries.add(new Entry(id, members, isParty));
      for (UUID m : members) {
         this.byPlayer.put(m, q);
         Player mp = Bukkit.getPlayer(m);
         if (mp != null) {
            this.plugin.tell(mp, "§aTakımlı PvP sırasına girdin: " + this.label(q) + " §7(" + q.waiting() + "/" + q.size * 2 + ") §8• §7çıkmak için menüde tekrar tıkla");
         }
      }
      this.notifyQueue(q, "§a+ " + (isParty ? p.getName() + " partisi (" + members.size() + ")" : p.getName()) + " §7sıraya girdi §8• §f" + q.waiting() + "/" + q.size * 2);
      this.announce(q, false);
      this.tryStart(q);
   }

   void leave(UUID id, boolean tellIt) {
      Queue q = this.byPlayer.get(id);
      if (q == null) {
         return;
      }
      Iterator<Entry> it = q.entries.iterator();
      while (it.hasNext()) {
         Entry e = it.next();
         if (e.members.contains(id)) {
            it.remove();
            for (UUID m : e.members) {
               this.byPlayer.remove(m);
               Player mp = Bukkit.getPlayer(m);
               if (mp != null && (tellIt || !m.equals(id))) {
                  this.plugin.tell(mp, "§eTakımlı PvP sırasından çıktın.");
               }
            }
            this.notifyQueue(q, "§c- " + this.name(id) + (e.party ? " partisi" : "") + " §7sıradan çıktı §8• §f" + q.waiting() + "/" + q.size * 2);
         }
      }
   }

   private boolean ready(Player p, boolean joining) {
      UUID id = p.getUniqueId();
      if (!this.plugin.partyReady(p) || this.plugin.arcadeBusy(id)) {
         return false;
      }
      PartyManager pm = this.parties();
      return pm == null || !pm.queued(id);
   }

   private void notifyQueue(Queue q, String msg) {
      for (Entry e : q.entries) {
         for (UUID m : e.members) {
            Player mp = Bukkit.getPlayer(m);
            if (mp != null) {
               this.plugin.tell(mp, msg);
            }
         }
      }
   }

   /** Lobideki herkese tiklanabilir duyuru (sira basina en fazla 30 sn'de bir). */
   private void announce(Queue q, boolean force) {
      if (q.entries.isEmpty()) {
         return;
      }
      String key = q.kit + ":" + q.size;
      long now = System.currentTimeMillis();
      Long last = this.announced.get(key);
      if (!force && last != null && now - last < 30000L) {
         return;
      }
      this.announced.put(key, now);
      int missing = q.size * 2 - q.waiting();
      TextComponent msg = new TextComponent("§d§l[TAKIMLI PVP] " + this.label(q) + " §7• §a" + q.waiting() + "/" + q.size * 2 + " §7bekliyor, §f" + missing + " §7kişi lazım! ");
      TextComponent click = new TextComponent("§a§l[KATIL]");
      click.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/takimpvp " + q.kit + " " + q.size));
      click.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ComponentBuilder("Tek başına ya da partinle katıl").create()));
      msg.addExtra(click);
      for (Player p : Bukkit.getOnlinePlayers()) {
         if (!this.byPlayer.containsKey(p.getUniqueId()) && this.plugin.partyReady(p) && !this.plugin.arcadeBusy(p.getUniqueId())) {
            p.spigot().sendMessage(msg);
         }
      }
   }

   // ------------------------------------------------------------ eslestirme

   private void tick() {
      for (Queue q : new ArrayList<Queue>(this.queues.values())) {
         // hazir olmayan (cikmis, maca girmis) gruplari temizle
         for (Entry e : new ArrayList<Entry>(q.entries)) {
            for (UUID m : e.members) {
               Player mp = Bukkit.getPlayer(m);
               if (mp == null || !this.readyQueued(mp)) {
                  this.leave(m, true);
                  break;
               }
            }
         }
         this.tryStart(q);
         this.announce(q, false);
      }
   }

   private boolean readyQueued(Player p) {
      return this.plugin.partyReady(p) && !this.plugin.arcadeBusy(p.getUniqueId());
   }

   private void tryStart(Queue q) {
      if (q.waiting() < q.size * 2) {
         return;
      }
      List<Entry> list = q.entries.size() > 16 ? q.entries.subList(0, 16) : q.entries;
      List<Entry> a = new ArrayList<Entry>();
      List<Entry> b = new ArrayList<Entry>();
      if (!this.pick(list, 0, q.size, a, Collections.<Entry>emptyList()) || !this.pick(list, 0, q.size, b, a)) {
         return;
      }
      List<UUID> ta = new ArrayList<UUID>();
      List<UUID> tb = new ArrayList<UUID>();
      for (Entry e : a) {
         ta.addAll(e.members);
      }
      for (Entry e : b) {
         tb.addAll(e.members);
      }
      List<UUID> ids = new ArrayList<UUID>();
      for (int i = 0; i < q.size; i++) {
         ids.add(ta.get(i));
         ids.add(tb.get(i));
      }
      PartyManager pm = this.parties();
      if (pm == null) {
         return;
      }
      try {
         pm.battles.start(ids, ta.get(0), "split", q.kit, q.kit);
      } catch (RuntimeException ex) {
         this.notifyQueue(q, "§eMaç başlatılamadı: §f" + ex.getMessage() + " §7Tekrar denenecek.");
         return;
      }
      q.entries.removeAll(a);
      q.entries.removeAll(b);
      for (UUID id : ids) {
         this.byPlayer.remove(id);
         Player p = Bukkit.getPlayer(id);
         if (p != null) {
            boolean red = ta.contains(id);
            this.plugin.tell(p, "§d§lTAKIMLI PVP §8• " + this.label(q) + " §8• §7Takımın: " + (red ? "§c" : "§9") + this.names(red ? ta : tb));
         }
      }
   }

   private String names(List<UUID> ids) {
      StringBuilder sb = new StringBuilder();
      for (UUID id : ids) {
         if (sb.length() > 0) {
            sb.append("§7, §f");
         }
         sb.append(this.name(id));
      }
      return sb.toString();
   }

   /** Kullanilmamis gruplardan toplami tam {@code need} olan bir alt kume secer (sira onceligi korunur). */
   private boolean pick(List<Entry> list, int from, int need, List<Entry> out, List<Entry> used) {
      if (need == 0) {
         return true;
      }
      for (int i = from; i < list.size(); i++) {
         Entry e = list.get(i);
         if (used.contains(e) || out.contains(e) || e.members.size() > need) {
            continue;
         }
         out.add(e);
         if (this.pick(list, i + 1, need - e.members.size(), out, used)) {
            return true;
         }
         out.remove(out.size() - 1);
      }
      return false;
   }

   // ------------------------------------------------------------ menuler

   static final class Menu implements InventoryHolder {
      final String kit;
      Inventory inventory;
      final Map<Integer, Object[]> actions = new HashMap<Integer, Object[]>();

      Menu(String kit) {
         this.kit = kit;
      }

      public Inventory getInventory() {
         return this.inventory;
      }
   }

   private static ItemStack pane() {
      Material m = KitRegistry.material("BLACK_STAINED_GLASS_PANE", "STAINED_GLASS_PANE");
      ItemStack it = PlayerMenus.item(m, " ");
      if ("STAINED_GLASS_PANE".equals(m.name())) {
         it.setDurability((short)15);
      }
      return it;
   }

   private Material icon(String kit) {
      try {
         Material m = this.kits().icon(kit);
         if (m != null) {
            return m;
         }
      } catch (RuntimeException e) {
      }
      return Material.IRON_SWORD;
   }

   private List<String> queueLore(Queue q, UUID viewer) {
      List<String> lore = new ArrayList<String>();
      lore.add("§7Sırada: §a" + q.waiting() + "§7/" + q.size * 2);
      for (Entry e : q.entries) {
         StringBuilder sb = new StringBuilder(e.party ? "§d★ Parti: §f" : "§7• §f");
         int i = 0;
         for (UUID m : e.members) {
            if (i++ > 0) {
               sb.append("§7, §f");
            }
            sb.append(this.name(m));
         }
         lore.add(sb.toString());
         if (lore.size() > 12) {
            lore.add("§7...");
            break;
         }
      }
      lore.add("");
      if (this.byPlayer.get(viewer) == q) {
         lore.add("§c▶ Tıkla: sıradan çık");
      } else {
         lore.add("§e▶ Tıkla: katıl §7(partin varsa partinle)");
      }
      return lore;
   }

   private ItemStack queueItem(Queue q, UUID viewer, Material icon) {
      List<String> lore = this.queueLore(q, viewer);
      ItemStack it = PlayerMenus.item(icon, (this.byPlayer.get(viewer) == q ? "§a§l✔ " : "") + this.label(q), lore.toArray(new String[0]));
      it.setAmount(Math.max(1, Math.min(64, q.waiting())));
      return it;
   }

   /** Takim Oyunlari menusundeki dugme icin kisa ozet. */
   List<String> summary() {
      List<String> lore = new ArrayList<String>();
      lore.add("§72v2 • 3v3 • 4v4 • 5v5 takım savaşları");
      lore.add("§7Tek başına ya da partinle sıraya gir.");
      lore.add("");
      List<Queue> act = this.active();
      if (act.isEmpty()) {
         lore.add("§8Şu an bekleyen sıra yok.");
      } else {
         lore.add("§aBekleyen sıralar:");
         for (int i = 0; i < act.size() && i < 6; i++) {
            Queue q = act.get(i);
            lore.add(" " + this.label(q) + " §8• §a" + q.waiting() + "/" + q.size * 2);
         }
      }
      lore.add("");
      lore.add("§e▶ Tıkla: takımlı PvP menüsü");
      return lore;
   }

   void open(Player p) {
      Menu m = new Menu(null);
      Inventory inv = Bukkit.createInventory(m, 54, "§8Takımlı PvP");
      m.inventory = inv;
      for (int i = 0; i < 54; i++) {
         inv.setItem(i, pane());
      }
      List<Queue> act = this.active();
      if (act.isEmpty()) {
         inv.setItem(4, PlayerMenus.item(Material.PAPER, "§7Bekleyen sıra yok", "§7Aşağıdan bir kit seç ve", "§7ilk sırayı sen başlat!"));
      } else {
         for (int i = 0; i < act.size() && i < 9; i++) {
            Queue q = act.get(i);
            inv.setItem(i, this.queueItem(q, p.getUniqueId(), this.icon(q.kit)));
            m.actions.put(i, new Object[]{q.kit, q.size});
         }
      }
      List<String> kits = this.kitIds();
      int[] slots = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
      for (int i = 0; i < kits.size() && i < slots.length; i++) {
         String kit = kits.get(i);
         int waiting = 0;
         for (int s : SIZES) {
            Queue q = this.queues.get(kit + ":" + s);
            if (q != null) {
               waiting += q.waiting();
            }
         }
         inv.setItem(slots[i], PlayerMenus.item(this.icon(kit), "§b§l" + this.kitName(kit), "§7Bekleyen: §a" + waiting, "", "§e▶ Tıkla: 2v2 - 5v5 seç"));
         m.actions.put(slots[i], new Object[]{kit});
      }
      inv.setItem(9, PlayerMenus.item(Material.BOOK, "§e§lNasıl çalışır?", "§7Bir kit ve takım boyu seç.", "§7Tek başına ya da partinle girebilirsin.", "§7Sıra dolunca partiler bölünmeden", "§7iki takım kurulur ve maç başlar.", "§7Parti: §f/party create §7+ §f/party invite"));
      if (this.byPlayer.containsKey(p.getUniqueId())) {
         inv.setItem(45, PlayerMenus.item(KitRegistry.material("BARRIER"), "§c§lSıradan çık", "§7" + this.label(this.byPlayer.get(p.getUniqueId()))));
         m.actions.put(45, new Object[]{"leave"});
      }
      inv.setItem(53, PlayerMenus.item(KitRegistry.material("BARRIER"), "§cKapat"));
      m.actions.put(53, new Object[]{"close"});
      p.openInventory(inv);
   }

   void openKit(Player p, String kit) {
      Menu m = new Menu(kit);
      String title = "§8Takımlı PvP » " + this.kitName(kit);
      Inventory inv = Bukkit.createInventory(m, 27, title.length() > 32 ? title.substring(0, 32) : title);
      m.inventory = inv;
      for (int i = 0; i < 27; i++) {
         inv.setItem(i, pane());
      }
      int[] slots = {10, 12, 14, 16};
      for (int i = 0; i < SIZES.length; i++) {
         Queue q = this.queue(kit, SIZES[i]);
         inv.setItem(slots[i], this.queueItem(q, p.getUniqueId(), this.icon(kit)));
         m.actions.put(slots[i], new Object[]{kit, SIZES[i]});
      }
      inv.setItem(22, PlayerMenus.item(Material.ARROW, "§7« Geri"));
      m.actions.put(22, new Object[]{"back"});
      p.openInventory(inv);
   }

   @EventHandler(priority = EventPriority.LOW)
   public void click(InventoryClickEvent e) {
      if (!(e.getInventory().getHolder() instanceof Menu) || !(e.getWhoClicked() instanceof Player)) {
         return;
      }
      e.setCancelled(true);
      Player p = (Player)e.getWhoClicked();
      Menu m = (Menu)e.getInventory().getHolder();
      if (e.getRawSlot() < 0 || e.getRawSlot() >= e.getInventory().getSize()) {
         return;
      }
      Object[] a = m.actions.get(e.getRawSlot());
      if (a == null) {
         return;
      }
      if (a.length == 2) {
         this.join(p, (String)a[0], (Integer)a[1]);
         if (m.kit == null) {
            this.open(p);
         } else {
            this.openKit(p, m.kit);
         }
      } else if ("leave".equals(a[0])) {
         this.leave(p.getUniqueId(), true);
         this.open(p);
      } else if ("close".equals(a[0])) {
         p.closeInventory();
      } else if ("back".equals(a[0])) {
         this.open(p);
      } else {
         this.openKit(p, (String)a[0]);
      }
   }

   @EventHandler(priority = EventPriority.LOW)
   public void drag(InventoryDragEvent e) {
      if (e.getInventory().getHolder() instanceof Menu) {
         e.setCancelled(true);
      }
   }

   @EventHandler
   public void quit(PlayerQuitEvent e) {
      this.leave(e.getPlayer().getUniqueId(), false);
   }

   @EventHandler(priority = EventPriority.LOWEST)
   public void command(PlayerCommandPreprocessEvent e) {
      String[] parts = e.getMessage().substring(1).trim().split("\\s+");
      String c = parts[0].toLowerCase(Locale.ROOT);
      if (!c.equals("takimpvp") && !c.equals("tpvp") && !c.equals("teampvp") && !c.equals("takımpvp")) {
         return;
      }
      e.setCancelled(true);
      Player p = e.getPlayer();
      if (parts.length >= 3) {
         try {
            int size = Integer.parseInt(parts[2]);
            if (this.kitIds().contains(parts[1]) && size >= 2 && size <= 5) {
               if (this.byPlayer.get(p.getUniqueId()) != this.queues.get(parts[1] + ":" + size)) {
                  this.join(p, parts[1], size);
               }
               return;
            }
         } catch (NumberFormatException ex) {
         }
      } else if (parts.length == 2 && (parts[1].equalsIgnoreCase("cik") || parts[1].equalsIgnoreCase("leave"))) {
         this.leave(p.getUniqueId(), true);
         return;
      }
      if (this.plugin.partyReady(p) || this.byPlayer.containsKey(p.getUniqueId())) {
         this.open(p);
      } else {
         this.plugin.tell(p, "§cŞu an takımlı PvP menüsünü açamazsın.");
      }
   }
}
