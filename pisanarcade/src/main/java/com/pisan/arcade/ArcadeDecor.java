package com.pisan.arcade;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Arcade bekleme lobisinin 3D suslemeleri: 3D "Pisan Arcade" logosu, her oyunun 3D adi ve donen simgesi,
 * NPC kaidelerinde parlayan halkalar, kristaller ve fenerler (arcade-pack/PisanArcade.zip, ad alani pisanarcade).
 *
 * Paket istege baglidir. Modeller sadece paketi yukleyen, 1.21.4+ ve tarayici olmayan istemcilere gosterilir;
 * digerleri eskisi gibi duz yazilari gorur.
 */
final class ArcadeDecor implements Listener {
   static final String TAG = "pisan_hub";
   static final String TITLE_TAG = "pisan_hub_title";
   static final int MODEL_PROTOCOL = 769;

   private record Spec(String id, Supplier<ItemDisplay> spawner, boolean spin) {
   }

   private final ArcadePlugin plugin;
   private final List<Spec> specs = new ArrayList<>();
   private final java.util.Map<String, ItemDisplay> live = new java.util.HashMap<>();
   private final Set<UUID> with3d = new HashSet<>();
   private int tick;

   ArcadeDecor(ArcadePlugin plugin) {
      this.plugin = plugin;
      CarRaceGame.PACK = this::has3d;
   }

   // ---------------------------------------------------------------- kurulum

   void setup(World w, int y, int[][] stations, String[] keys, Location spawn) {
      this.clear();
      double floor = y + 1.0;
      for (int i = 0; i < stations.length; i++) {
         String k = keys[stations[i][2]];
         double sx = stations[i][0] + 0.5, sz = stations[i][1] + 0.5;
         float yaw = yawTo(sx, sz, spawn);
         Location base = new Location(w, sx, floor, sz);
         // halka: model y 0..1.2 -> taban = merkez - 8/16*olcek
         this.add("ring_" + k, base.clone().add(0, 0.5 * 1.6 + 0.02, 0), "ring_" + k, 1.6F, yaw, false);
         this.add("name_" + k, base.clone().add(0, 5.3, 0), "name_" + k, 1.15F, yaw, false);
         this.add("icon_" + k, base.clone().add(0, 7.0, 0), "icon_" + k, 1.05F, yaw, true);
      }
      this.add("logo", new Location(w, 0.5, y + 12.0, -15.0), "logo", 4.2F, 0.0F, false);
      this.add("crystal_logo", new Location(w, 0.5, y + 17.5, -15.0), "crystal_logo", 1.8F, 0.0F, true);
      String[] cr = {"tntrun", "spleef", "blockparty", "kartopu"};
      int[] crDeg = {-115, -65, 65, 115};
      for (int i = 0; i < 4; i++) {
         double a = Math.toRadians(crDeg[i]);
         Location l = new Location(w, 0.5 + Math.sin(a) * 13.0, y + 3.0, 0.5 - Math.cos(a) * 13.0);
         this.add("crystal_" + i, l, "crystal_" + cr[i], 1.0F, 0.0F, true);
      }
      for (int deg = 30; deg < 360; deg += 60) {
         double a = Math.toRadians(deg);
         Location l = new Location(w, 0.5 + Math.sin(a) * 17.5, floor + 24 / 16.0 * 1.4, 0.5 - Math.cos(a) * 17.5);
         this.add("lamp_" + deg, l, "lamp", 1.4F, 0.0F, false);
      }
      for (Spec s : this.specs) {
         this.spawn(s);
      }
      Bukkit.getScheduler().runTaskTimer(this.plugin, this::tick, 40L, 40L);
   }

   void clear() {
      for (ItemDisplay d : this.live.values()) {
         if (d.isValid()) {
            d.remove();
         }
      }
      this.live.clear();
      this.specs.clear();
   }

   private void add(String id, Location l, String model, float scale, float yaw, boolean spin) {
      this.specs.add(new Spec(id, () -> this.model(l, model, scale, yaw), spin));
   }

   private void spawn(Spec s) {
      ItemDisplay d = s.spawner().get();
      this.live.put(s.id(), d);
      for (Player p : Bukkit.getOnlinePlayers()) {
         if (this.with3d.contains(p.getUniqueId())) {
            p.showEntity(this.plugin, d);
         }
      }
   }

   private ItemDisplay model(Location l, String model, float scale, float yaw) {
      Location loc = l.clone();
      // ItemDisplay modeli varlik yonune gore 180 derece donuk cizer: on yuz (+z) icin yaw'a 180 ekle
      loc.setYaw(yaw + 180.0F);
      loc.setPitch(0.0F);
      return l.getWorld().spawn(loc, ItemDisplay.class, d -> {
         ItemStack it = new ItemStack(Material.PAPER);
         it.editMeta(m -> m.setItemModel(new NamespacedKey("pisanarcade", model)));
         d.setItemStack(it);
         d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
         d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
         d.setBrightness(new Display.Brightness(15, 15));
         d.setViewRange(4.0F);
         d.setPersistent(false);
         d.setVisibleByDefault(false);
         d.addScoreboardTag(TAG);
      });
   }

   private static float yawTo(double x, double z, Location target) {
      double dx = target.getX() - x, dz = target.getZ() - z;
      return (float) Math.toDegrees(Math.atan2(-dx, dz));
   }

   /** Her 2 saniyede: eksilenleri yeniden kur, simgeleri dondurup suzdur. */
   private void tick() {
      this.tick++;
      for (Spec s : this.specs) {
         ItemDisplay d = this.live.get(s.id());
         if (d == null || !d.isValid()) {
            this.spawn(s);
            continue;
         }
         if (!s.spin()) {
            continue;
         }
         Transformation t = d.getTransformation();
         d.setInterpolationDelay(0);
         d.setInterpolationDuration(40);
         float ang = (float) Math.toRadians((this.tick % 4) * 90 + 90);
         float bob = this.tick % 2 == 0 ? 0.15F : -0.15F;
         d.setTransformation(new Transformation(new Vector3f(0.0F, bob, 0.0F), new Quaternionf().rotationY(ang), t.getScale(), new Quaternionf()));
      }
   }

   // ---------------------------------------------------------------- paket ve gorunurluk

   private String packUrl() {
      return this.plugin.getConfig().getString("hub-pack.url", "");
   }

   private String packSha1() {
      return this.plugin.getConfig().getString("hub-pack.sha1", "");
   }

   /** Paket kimligi: Pisan Games lobisi ayni kimlikle onceden indirtir (istemci onbellegi kimlik + SHA1). */
   private UUID packId() {
      String url = this.packUrl();
      String file = url.substring(url.lastIndexOf('/') + 1);
      return UUID.nameUUIDFromBytes(("pisanarcade:" + file).getBytes(StandardCharsets.UTF_8));
   }

   static boolean webClient(Player p) {
      String b = p.getClientBrandName();
      if (b == null) {
         return false;
      }
      b = b.toLowerCase(java.util.Locale.ROOT);
      return b.contains("pisan-web") || b.contains("web-client");
   }

   static int protocol(UUID id) {
      try {
         Class<?> via = Class.forName("com.viaversion.viaversion.api.Via");
         Object api = via.getMethod("getAPI").invoke(null);
         int v = (int) api.getClass().getMethod("getPlayerVersion", UUID.class).invoke(api, id);
         return v < 0 ? Integer.MAX_VALUE : v;
      } catch (Throwable t) {
         return Integer.MAX_VALUE;
      }
   }

   boolean has3d(UUID id) {
      return this.with3d.contains(id);
   }

   @EventHandler
   public void join(PlayerJoinEvent e) {
      Player p = e.getPlayer();
      this.with3d.remove(p.getUniqueId());
      if (this.packUrl().isBlank() || this.packSha1().isBlank()) {
         return;
      }
      Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
         if (!p.isOnline() || p.getClientBrandName() == null || webClient(p) || protocol(p.getUniqueId()) < MODEL_PROTOCOL) {
            return;
         }
         p.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
            .packs(ResourcePackInfo.resourcePackInfo(this.packId(), URI.create(this.packUrl()), this.packSha1()))
            .required(false)
            .replace(true)
            .prompt(Component.text("PISAN ARCADE", NamedTextColor.GOLD, TextDecoration.BOLD)
               .append(Component.text(" 3D paket (3D lobi, araba modelleri)", NamedTextColor.WHITE))));
      }, 30L);
   }

   @EventHandler
   public void status(PlayerResourcePackStatusEvent e) {
      if (this.packUrl().isBlank() || !e.getID().equals(this.packId())) {
         return;
      }
      Player p = e.getPlayer();
      this.plugin.getLogger().info(p.getName() + " arcade paketi " + e.getStatus());
      if (e.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
         this.with3d.add(p.getUniqueId());
         this.apply(p);
      }
   }

   @EventHandler
   public void quit(PlayerQuitEvent e) {
      this.with3d.remove(e.getPlayer().getUniqueId());
   }

   /** 3D gorenler modelleri gorur, duz "PISAN ARCADE" basligini gormez. */
   void apply(Player p) {
      boolean on = this.with3d.contains(p.getUniqueId());
      for (ItemDisplay d : this.live.values()) {
         if (on) {
            p.showEntity(this.plugin, d);
         } else {
            p.hideEntity(this.plugin, d);
         }
      }
      World w = this.plugin.hub.world;
      if (w != null) {
         for (Entity en : w.getEntitiesByClass(org.bukkit.entity.TextDisplay.class)) {
            if (en.getScoreboardTags().contains(TITLE_TAG)) {
               if (on) {
                  p.hideEntity(this.plugin, en);
               } else {
                  p.showEntity(this.plugin, en);
               }
            }
         }
      }
   }
}
