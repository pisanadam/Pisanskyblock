package com.pisan.arcade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

/** Pisan Arcade: BedWars, SkyWars ve TNT Run icin bagimsiz sunucu eklentisi. */
public final class ArcadePlugin extends JavaPlugin implements Listener {
   Arcade arcade;
   ArcadeHub hub;
   private final Map<UUID, Scoreboard> hubBoards = new HashMap<>();

   @Override
   public void onEnable() {
      this.saveDefaultConfig();
      this.hub = new ArcadeHub(this);
      this.hub.setup();
      this.arcade = new Arcade(this);
      this.arcade.enable();
      this.getServer().getPluginManager().registerEvents(this, this);
      this.getServer().getPluginManager().registerEvents(this.hub, this);
      Bukkit.getScheduler().runTaskTimer(this, this::boards, 40L, 40L);
      for (Player p : Bukkit.getOnlinePlayers()) {
         this.toLobby(p);
      }
   }

   @Override
   public void onDisable() {
      if (this.arcade != null) {
         this.arcade.shutdown();
      }
      if (this.hub != null) {
         this.hub.clear();
      }
   }

   // ---------------------------------------------------------------- Arcade'in kullandigi yardimcilar

   void tell(CommandSender sender, String message) {
      sender.sendMessage("§d§lArcade §8» §7" + message);
   }

   void teleport(Player p, Location location) {
      if (!p.teleport(location)) {
         throw new IllegalStateException("Oyuncu isinlanamadi: " + p.getName());
      }
   }

   boolean partyReady(Player p) {
      return true;
   }

   void clean(Player p) {
      p.closeInventory();
      p.setGameMode(GameMode.SURVIVAL);
      p.setAllowFlight(false);
      p.setFlying(false);
      p.getInventory().clear();
      p.getInventory().setArmorContents(new ItemStack[4]);
      p.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
      p.setItemOnCursor(null);
      for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) {
         p.removePotionEffect(e.getType());
      }
      p.setHealth(p.getAttribute(Attribute.MAX_HEALTH).getValue());
      p.setFoodLevel(20);
      p.setSaturation(10.0F);
      p.setFireTicks(0);
      p.setFallDistance(0.0F);
      p.setExp(0.0F);
      p.setLevel(0);
   }

   void toLobby(Player p) {
      if (!p.isOnline() || p.isDead()) {
         return;
      }
      this.clean(p);
      p.setGameMode(GameMode.ADVENTURE);
      this.teleport(p, this.hub.spawn());
      this.hub.hotbar(p);
      this.board(p);
   }

   // ---------------------------------------------------------------- olaylar

   @EventHandler
   public void join(PlayerJoinEvent e) {
      Player p = e.getPlayer();
      e.setJoinMessage(null);
      Bukkit.getScheduler().runTask(this, () -> {
         if (p.isOnline()) {
            this.toLobby(p);
            this.tell(p, "Hoş geldin! Bir NPC'ye tıkla ya da zümrüdü kullan.");
         }
      });
      this.arcade.joined(p);
   }

   @EventHandler
   public void quit(PlayerQuitEvent e) {
      e.setQuitMessage(null);
      this.arcade.leave(e.getPlayer(), true);
      this.hubBoards.remove(e.getPlayer().getUniqueId());
   }

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void chat(AsyncPlayerChatEvent e) {
      e.setFormat(this.arcade.chatTag(e.getPlayer().getUniqueId()) + " §f%s§8: §7%s");
   }

   @Override
   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if (!(sender instanceof Player p)) {
         sender.sendMessage("Bu komut oyun icinden kullanilir.");
         return true;
      }
      if (this.arcade.inGame(p.getUniqueId())) {
         this.arcade.leaveToLobby(p);
      } else {
         this.toLobby(p);
      }
      return true;
   }

   // ---------------------------------------------------------------- hub skor tablosu

   private void boards() {
      for (Player p : Bukkit.getOnlinePlayers()) {
         if (!this.arcade.inGame(p.getUniqueId())) {
            this.board(p);
         }
      }
   }

   void board(Player p) {
      Scoreboard sb = this.hubBoards.computeIfAbsent(p.getUniqueId(), k -> Bukkit.getScoreboardManager().getNewScoreboard());
      Objective old = sb.getObjective("hub");
      if (old != null) {
         old.unregister();
      }
      Objective o = sb.registerNewObjective("hub", "dummy", "§d§lPISAN ARCADE");
      o.setDisplaySlot(DisplaySlot.SIDEBAR);
      UUID id = p.getUniqueId();
      ArcadeStats st = this.arcade.stats;
      int lv = st.level(id);
      List<String> lines = new ArrayList<>();
      lines.add("§8" + Bukkit.getOnlinePlayers().size() + " çevrim içi");
      lines.add(" ");
      lines.add("§7Seviye: " + ArcadeStats.color(lv) + lv + "✫");
      lines.add("§7XP: §f" + st.get(id, "xp") + "§8/§f" + ArcadeStats.levelFloor(lv + 1));
      lines.add("  ");
      lines.add("§7Galibiyet: §a" + st.get(id, "wins"));
      lines.add("§7Öldürme: §f" + st.get(id, "kills"));
      lines.add("§7Final: §f" + st.get(id, "finals") + " §8• §7Yatak: §f" + st.get(id, "beds"));
      lines.add("   ");
      lines.add("§7BedWars: §f" + (this.arcade.waiting(ArcadeMode.BW_SOLO) + this.arcade.waiting(ArcadeMode.BW_DUO) + this.arcade.waiting(ArcadeMode.BW_TRIO)
            + this.arcade.playing(ArcadeMode.BW_SOLO) + this.arcade.playing(ArcadeMode.BW_DUO) + this.arcade.playing(ArcadeMode.BW_TRIO)));
      lines.add("§7SkyWars: §f" + (this.arcade.waiting(ArcadeMode.SW_SOLO) + this.arcade.waiting(ArcadeMode.SW_DUO)
            + this.arcade.playing(ArcadeMode.SW_SOLO) + this.arcade.playing(ArcadeMode.SW_DUO)));
      lines.add("§7TNT Run: §f" + (this.arcade.waiting(ArcadeMode.TNTRUN) + this.arcade.playing(ArcadeMode.TNTRUN)));
      lines.add("    ");
      lines.add("§dpisan arcade");
      int score = lines.size();
      for (String line : lines) {
         o.getScore(line).setScore(score--);
      }
      if (p.getScoreboard() != sb) {
         p.setScoreboard(sb);
      }
   }
}
