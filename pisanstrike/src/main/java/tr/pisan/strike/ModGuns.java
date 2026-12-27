package tr.pisan.strike;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.messaging.PluginMessageListener;

/**
 * "Tactical Arsenal" (Counter Craft) istemci modu destegi. Modu kurulu oyuncu silahlari modun kendi
 * modeli, eli, animasyonu ve durbunuyle gorur; modsuz oyuncu icin hicbir sey degismez.
 *
 * Mod silahi ancak elindeki esya GERCEKTEN modun esyasiysa taniyor. Paper'da o esya kayitli olmadigi icin
 * sunucu normal esyayi yollar; bu sinif oyuncunun baglantisinda, en dista (Via/Grim'den sonra), esyanin
 * numarasini modun numarasiyla degistirir: modun esyalari istemcide vanilla listesinin sonuna eklenir.
 * Hasar, mermi, para ve isabet yine Strike'ta hesaplanir; mod sadece gorunum ve tus.
 * Modun dosyalari dagitilmaz, sadece oyuncunun kurdugu mod kullanilir.
 */
final class ModGuns implements Listener, PluginMessageListener {
   static final String FIRE = "tactical_arsenal:fire";
   static final String RELOAD = "tactical_arsenal:reload";
   /** Istemcinin dinledigi kanal; bildirirse mod kurulu demektir. */
   static final String TRACER = "tactical_arsenal:tracer";
   private static final String OUT = "strike-mod-out";
   private static final String IN = "strike-mod-in";
   /** 2.2.0 - 2.2.2 surumlerinin esya kayit sirasi: once zirh ve bicaklar, sonra silahlar (cs2_weapons.json sirasi). */
   private static final List<String> ORDER = List.of(
      "cs_helmet", "cs_kevlar", "knife", "karambit", "butterfly",
      "desert_eagle", "revolver", "elite", "fiveseven", "cz75a", "glock", "tec9", "hkp2000", "usp_silencer", "p250",
      "mac10", "p90", "ump45", "bizon", "mp7", "mp5sd", "mp9", "ak47", "aug", "awp", "famas", "g3sg1", "galilar", "m4a4",
      "m4a1_silencer", "scar20", "sg556", "ssg08", "m249", "xm1014", "mag7", "negev", "sawedoff", "nova");
   /** Mermi mermi doldurulan pompalilar: {ilk mermi sn, mermi basina sn} (modun animasyonuyla ayni). */
   private static final Map<String, double[]> SHELLS = Map.of(
      "nova", new double[]{0.327, 0.467}, "sawedoff", new double[]{0.327, 0.467}, "xm1014", new double[]{0.42, 0.6});
   /** 3'lu atis (glock, famas): {atislar arasi ms, iki seri arasi ms}. */
   private static final Map<String, long[]> BURST = Map.of("glock", new long[]{50L, 500L}, "famas", new long[]{75L, 550L});

   /** 2.2.1 ve oncesi 26.3'te tusu yukari oka kaydediyordu; ayar dosyasinda oyle kalmis olabilir. */
   private static final String KEY_TIP = "§e★ §7Animasyonlu şarjör: §fR§7. Eski sürümü kurmuştuysan ve R çalışmıyorsa: §fAyarlar → Kontroller → Tuş Atamaları → Şarjör değiştir → R§7.";

   static final class Session {
      final Channel channel;
      volatile boolean on;
      /** oyuncunun macindaki mermi tablosu (netty is parcacigi okur) */
      volatile Map<String, int[]> ammo;
      volatile ChannelHandlerContext out;
      String sentUid;
      int sentMag = -1;
      int sentReserve = -1;
      double budget;
      long lastFire;
      double tokens = 3.0;
      long tokensAt;
      int burst;
      /** durbunlu silahla normal hizda yuruyor mu (Grim is parcacigi okur, bkz. hookGrim) */
      volatile boolean slowScope;
      org.bukkit.Location last;
      int air;
      double lastStep;
      long burstStart;
      long nextBurst;

      Session(Channel c) {
         this.channel = c;
      }
   }

   private final StrikePlugin plugin;
   private final NamespacedKey offKey;
   private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
   private boolean ready;
   private boolean grimHooked;

   // --- sunucu ici siniflar (yansima)
   private Object registryAccess;
   private Constructor<?> bufCtor;
   private Object stackCodec;
   private Method decode;
   private Method mirror;
   private Method dataRead;
   private Method dataValue;
   private Class<?> stackClass;
   private int vanillaItems;
   private int compDamage;
   private int compCustomData;
   private int compAttributes;
   private int idContent = -1, idSlot = -1, idInv = -1, idCursor = -1, idEquip = -1, idData = -1, idClick = -1;

   ModGuns(StrikePlugin plugin) {
      this.plugin = plugin;
      this.offKey = new NamespacedKey(plugin, "modsilah_kapali");
      try {
         this.reflect();
         this.ready = true;
      } catch (Throwable t) {
         plugin.getLogger().warning("Tactical Arsenal destegi kapali (sunucu surumu uymuyor): " + t);
         return;
      }

      Bukkit.getPluginManager().registerEvents(this, plugin);
      Bukkit.getMessenger().registerIncomingPluginChannel(plugin, FIRE, this);
      Bukkit.getMessenger().registerIncomingPluginChannel(plugin, RELOAD, this);
      Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
      for (Player p : Bukkit.getOnlinePlayers()) {
         this.detect(p);
      }
   }

   private void reflect() throws Exception {
      Object server = Bukkit.getServer().getClass().getMethod("getServer").invoke(Bukkit.getServer());
      this.registryAccess = server.getClass().getMethod("registryAccess").invoke(server);
      Class<?> buf = Class.forName("net.minecraft.network.RegistryFriendlyByteBuf");
      this.bufCtor = buf.getConstructor(ByteBuf.class, Class.forName("net.minecraft.core.RegistryAccess"));
      this.stackClass = Class.forName("net.minecraft.world.item.ItemStack");
      this.stackCodec = this.stackClass.getField("OPTIONAL_STREAM_CODEC").get(null);
      this.decode = Class.forName("net.minecraft.network.codec.StreamDecoder").getMethod("decode", Object.class);
      this.mirror = mirrorMethod(Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack"), this.stackClass);
      Class<?> dv = Class.forName("net.minecraft.network.syncher.SynchedEntityData$DataValue");
      this.dataRead = dv.getMethod("read", buf, int.class);
      this.dataValue = dv.getMethod("value");
      Class<?> regs = Class.forName("net.minecraft.core.registries.BuiltInRegistries");
      Class<?> idMap = Class.forName("net.minecraft.core.IdMap");
      this.vanillaItems = (Integer) idMap.getMethod("size").invoke(regs.getField("ITEM").get(null));
      Object comps = regs.getField("DATA_COMPONENT_TYPE").get(null);
      Method getId = idMap.getMethod("getId", Object.class);
      Class<?> dc = Class.forName("net.minecraft.core.component.DataComponents");
      this.compDamage = (Integer) getId.invoke(comps, dc.getField("DAMAGE").get(null));
      this.compCustomData = (Integer) getId.invoke(comps, dc.getField("CUSTOM_DATA").get(null));
      this.compAttributes = (Integer) getId.invoke(comps, dc.getField("ATTRIBUTE_MODIFIERS").get(null));

      Class<?> gp = Class.forName("net.minecraft.network.protocol.game.GameProtocols");
      Map<String, Integer> cb = packetIds(gp.getField("CLIENTBOUND_TEMPLATE"));
      Map<String, Integer> sb = packetIds(gp.getField("SERVERBOUND_TEMPLATE"));
      this.idContent = cb.get("container_set_content");
      this.idSlot = cb.get("container_set_slot");
      this.idInv = cb.get("set_player_inventory");
      this.idCursor = cb.get("set_cursor_item");
      this.idEquip = cb.get("set_equipment");
      this.idData = cb.get("set_entity_data");
      this.idClick = sb.get("container_click");
   }

   /** 26.3'te adi asBukkitMirror; onceki surumlerde asCraftMirror. */
   private static Method mirrorMethod(Class<?> craft, Class<?> nms) throws NoSuchMethodException {
      try {
         return craft.getMethod("asBukkitMirror", nms);
      } catch (NoSuchMethodException e) {
         return craft.getMethod("asCraftMirror", nms);
      }
   }

   private static Map<String, Integer> packetIds(Field template) throws Exception {
      Map<String, Integer> ids = new HashMap<>();
      Object details = Class.forName("net.minecraft.network.ProtocolInfo$DetailsProvider").getMethod("details").invoke(template.get(null));
      Class<?> visitor = Class.forName("net.minecraft.network.ProtocolInfo$Details$PacketVisitor");
      Method typeId = Class.forName("net.minecraft.network.protocol.PacketType").getMethod("id");
      Object v = Proxy.newProxyInstance(ModGuns.class.getClassLoader(), new Class<?>[]{visitor}, (self, m, a) -> {
         if (m.getName().equals("accept")) {
            String id = typeId.invoke(a[0]).toString();
            ids.put(id.substring(id.indexOf(':') + 1), (Integer) a[1]);
         }

         return null;
      });
      Class.forName("net.minecraft.network.ProtocolInfo$Details").getMethod("listPackets", visitor).invoke(details, v);
      return ids;
   }

   // ------------------------------------------------------------------ algilama
   @EventHandler
   public void channel(PlayerRegisterChannelEvent e) {
      if (e.getChannel().equals(TRACER)) {
         this.enable(e.getPlayer());
      }
   }

   @EventHandler
   public void join(PlayerJoinEvent e) {
      this.detect(e.getPlayer());
   }

   @EventHandler
   public void quit(PlayerQuitEvent e) {
      this.sessions.remove(e.getPlayer().getUniqueId());
   }

   private void detect(Player p) {
      if (p.getListeningPluginChannels().contains(TRACER)) {
         this.enable(p);
      }
   }

   private void enable(Player p) {
      if (!this.ready || this.sessions.containsKey(p.getUniqueId()) || !this.plugin.getConfig().getBoolean("mod-guns", true)) {
         return;
      }

      // esya numaralari surume baglidir: sadece sunucuyla ayni surumdeki istemci
      int proto = Anim.clientProtocol(p);
      if (proto > 0 && proto != Bukkit.getUnsafe().getProtocolVersion()) {
         p.sendMessage("§eTactical Arsenal modun algılandı ama sürümün farklı; mod silahları için §f26.3§e ile gir.");
         return;
      }

      this.hookGrim();
      try {
         Object handle = p.getClass().getMethod("getHandle").invoke(p);
         Object listener = handle.getClass().getField("connection").get(handle);
         Object conn = listener.getClass().getField("connection").get(listener);
         Session s = new Session((Channel) conn.getClass().getField("channel").get(conn));
         s.on = !p.getPersistentDataContainer().has(this.offKey, PersistentDataType.BYTE);
         this.sessions.put(p.getUniqueId(), s);
         s.channel.eventLoop().execute(() -> {
            this.inject(s);
            Bukkit.getScheduler().runTask(this.plugin, () -> this.refresh(p));
         });
         this.plugin.getLogger().info(p.getName() + ": Tactical Arsenal modu algilandi" + (s.on ? "" : " (oyuncu kapatmis)"));
         p.sendMessage(s.on
            ? "§a✔ Tactical Arsenal algılandı: §fmodun silahları açık. §7Sol tık ateş · Sağ tık dürbün · F şarjör · kapatmak için §f/modsilah"
            : "§7Tactical Arsenal kurulu ama mod silahları kapalı. Açmak için §f/modsilah");
         if (s.on) {
            p.sendMessage(KEY_TIP);
         }
      } catch (Throwable t) {
         this.sessions.remove(p.getUniqueId());
         this.plugin.getLogger().warning("Mod silahlari acilamadi (" + p.getName() + "): " + t);
      }
   }

   /**
    * Mod durbunle bakarken yurume tusunu istemcide kisiyor (oyuncu YAVASLIYOR); Grim boyle bir yavaslamayi bilmedigi
    * icin her adimda "Simulation" uyarisi verip oyuncuyu geri cekiyor. Sadece bu uyari, sadece durbunlu silah
    * elindeki modlu oyuncuda ve hareketi normal yurume/ziplama sinirlari icindeyken yok sayilir. Grim'in ayarina dokunulmaz.
    */
   private void hookGrim() {
      org.bukkit.plugin.Plugin grim = this.grimHooked ? null : Bukkit.getPluginManager().getPlugin("GrimAC");
      if (grim == null) {
         return;
      }

      this.grimHooked = true;
      try {
         ClassLoader cl = grim.getClass().getClassLoader();
         Class<? extends org.bukkit.event.Event> flag = Class.forName("ac.grim.grimac.api.events.FlagEvent", true, cl).asSubclass(org.bukkit.event.Event.class);
         Method user = flag.getMethod("getUser");
         Method check = flag.getMethod("getCheck");
         Method uuid = Class.forName("ac.grim.grimac.api.GrimUser", true, cl).getMethod("getUniqueId");
         Method name = Class.forName("ac.grim.grimac.api.AbstractCheck", true, cl).getMethod("getCheckName");
         Bukkit.getPluginManager().registerEvent(flag, this, org.bukkit.event.EventPriority.LOWEST, (l, e) -> {
            try {
               if (flag.isInstance(e) && "Simulation".equals(name.invoke(check.invoke(e)))) {
                  Session s = this.sessions.get((UUID) uuid.invoke(user.invoke(e)));
                  if (s != null && s.on && s.slowScope) {
                     ((org.bukkit.event.Cancellable) e).setCancelled(true);
                  }
               }
            } catch (ReflectiveOperationException ignored) {
            }
         }, this.plugin);
      } catch (Throwable t) {
         this.plugin.getLogger().warning("Grim'e baglanilamadi, durbunle yurume uyarisi suzulmeyecek: " + t);
      }
   }

   /** Durbunlu silahla, yurume/ziplama sinirlari icinde mi (ucma ve hizlanma haric)? */
   private static boolean slowScope(Session s, Player p, Weapon w) {
      org.bukkit.Location now = p.getLocation();
      org.bukkit.Location old = s.last;
      s.last = now;
      boolean ground = !p.getWorld().getBlockAt(now.getBlockX(), (int) Math.floor(now.getY() - 0.1), now.getBlockZ()).isPassable();
      s.air = ground ? 0 : s.air + 1;
      if (w == null || !w.scope || old == null || old.getWorld() != now.getWorld()) {
         return false;
      }

      double d = Math.hypot(now.getX() - old.getX(), now.getZ() - old.getZ());
      double dy = now.getY() - old.getY();
      // iki tikin ortalamasi: ayni tikte ust uste gelen paketler hiz gibi gorunmesin
      double avg = (d + s.lastStep) / 2.0;
      s.lastStep = d;
      return avg <= 0.24 && (s.air <= 14 || dy < -0.4);
   }

   private void inject(Session s) {
      ChannelPipeline pl = s.channel.pipeline();
      if (pl.get(OUT) != null || !s.channel.isActive()) {
         return;
      }

      // en disa (aga en yakin): Via ve Grim paketin normal halini gorur
      pl.addAfter(pl.get("compress") != null ? "compress" : "prepender", OUT, new Outgoing(s));
      pl.addAfter(pl.get("decompress") != null ? "decompress" : "splitter", IN, new Incoming());
   }

   /** true: oyuncunun elindeki silahlar su an modunkiler. */
   boolean active(Player p) {
      Session s = p == null ? null : this.sessions.get(p.getUniqueId());
      return s != null && s.on;
   }

   /** Modlu gorunumu acar/kapatir. */
   /** Modrinth'teki 2.2.2 (Fabric, 1.21.11 - 26.4.1); Strike'ta yalniz sunucuyla ayni surumde (26.3) calisir. Mod guncellenirse ORDER ile birlikte degistirilir. */
   private static final String MOD_URL = "https://modrinth.com/mod/counter-craft-cs-mod/version/2dii9jSe";
   private static final String FABRIC_API_URL = "https://modrinth.com/mod/fabric-api/versions?g=26.3";

   /** Modu olmayan Java oyuncusuna oneri (mobil/tarayici oyuncusu mod kuramaz). */
   void suggest(Player p) {
      String brand = p.getClientBrandName();
      if (!this.ready || !this.plugin.getConfig().getBoolean("mod-guns", true) || this.sessions.containsKey(p.getUniqueId())
         || p.getName().startsWith("(mobil)") || this.plugin.webVerified.contains(p.getUniqueId()) || brand != null && brand.contains("PisanMobil")) {
         return;
      }

      p.sendMessage("§8§m                                                            ");
      p.sendMessage("§6§l★ PİSAN STRIKE'I GERÇEK SİLAHLARLA OYNA");
      p.sendMessage("§eTactical Arsenal§f modunu kur: gerçekçi silah modelleri, CS2 tutuşu, dürbün ve şarjör animasyonları.");
      p.sendMessage("§71. §fMinecraft 26.3§7 için §fFabric§7 kur.");
      p.sendMessage("§72. Aşağıdaki iki dosyayı indirip §fmods§7 klasörüne koy.");
      p.sendMessage("§73. Oyunu Fabric 26.3 ile açıp gir, silahlar kendiliğinden gelir.");
      this.sendLinks(p);
      p.sendMessage("§8İsteğe bağlı, modsuz da aynen oynayabilirsin.");
      p.sendMessage("§8§m                                                            ");
      p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BELL, 0.6F, 1.2F);
   }

   void sendLinks(Player p) {
      p.spigot().sendMessage(link("§a§l[MODU İNDİR]", MOD_URL), new net.md_5.bungee.api.chat.TextComponent("  "), link("§b§l[FABRIC API]", FABRIC_API_URL),
         new net.md_5.bungee.api.chat.TextComponent(net.md_5.bungee.api.chat.TextComponent.fromLegacyText("  §7← tıkla (Modrinth)")));
   }

   private static net.md_5.bungee.api.chat.TextComponent link(String text, String url) {
      net.md_5.bungee.api.chat.TextComponent c = new net.md_5.bungee.api.chat.TextComponent(net.md_5.bungee.api.chat.TextComponent.fromLegacyText(text));
      c.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.OPEN_URL, url));
      c.setHoverEvent(new net.md_5.bungee.api.chat.HoverEvent(net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT, new net.md_5.bungee.api.chat.hover.content.Text(url)));
      return c;
   }

   void toggle(Player p) {
      Session s = this.sessions.get(p.getUniqueId());
      if (s == null) {
         p.sendMessage("§cTactical Arsenal modu sende kurulu görünmüyor. §7Gerekenler: Minecraft 26.3, Fabric, Fabric API, Tactical Arsenal 2.2.2. Modsuz da aynen oynayabilirsin.");
         this.sendLinks(p);
         return;
      }

      s.on = !s.on;
      if (s.on) {
         p.getPersistentDataContainer().remove(this.offKey);
      } else {
         p.getPersistentDataContainer().set(this.offKey, PersistentDataType.BYTE, (byte) 1);
      }

      Game g = this.plugin.gameOf.get(p.getUniqueId());
      if (g != null && g.players.get(p.getUniqueId()) != null) {
         this.plugin.anim.stop(p);
         g.unscope(p, g.players.get(p.getUniqueId()));
      }

      this.refresh(p);
      p.sendMessage(s.on ? "§aMod silahları açıldı. §7Sol tık ateş, sağ tık dürbün, F şarjör." : "§eMod silahları kapatıldı, normal görünüm açık. §7Sağ tık ateş, sol tık dürbün, F/Q şarjör.");
   }

   private void refresh(Player p) {
      if (!p.isOnline()) {
         return;
      }

      Session s = this.sessions.get(p.getUniqueId());
      if (s != null) {
         s.sentUid = null;
      }

      p.updateInventory();
      for (Player o : p.getWorld().getPlayers()) {
         if (o != p && p.canSee(o)) {
            for (org.bukkit.inventory.EquipmentSlot sl : List.of(org.bukkit.inventory.EquipmentSlot.HAND)) {
               p.sendEquipmentChange(o, sl, o.getInventory().getItem(sl));
            }
         }
      }
   }

   // ------------------------------------------------------------------ atis ve sarjor
   @Override
   public void onPluginMessageReceived(String ch, Player p, byte[] d) {
      Session s = this.sessions.get(p.getUniqueId());
      Game g = this.plugin.gameOf.get(p.getUniqueId());
      Game.PS ps = g == null ? null : g.players.get(p.getUniqueId());
      if (s == null || !s.on || ps == null || !ps.alive) {
         return;
      }

      ItemStack it = p.getInventory().getItemInMainHand();
      Weapon w = this.plugin.weaponOf(it);
      String uid = this.plugin.uidOf(it);
      if (w == null || !w.gun() || uid == null) {
         return;
      }

      if (ch.equals(RELOAD)) {
         if (ps.reloadingItem == null) {
            ps.modReload = true;
            g.reload(p, ps, w, uid);
            ps.modReload = ps.reloadingItem != null;
         }
      } else if (ch.equals(FIRE) && d.length == 3 && d[2] != 0) {
         this.fire(p, s, g, ps, w, uid, d[0] != 0, d[1] != 0);
      }
   }

   /** Istemcinin atis sayacini birebir izler: ekrandaki her tepme bir mermi olsun. */
   private void fire(Player p, Session s, Game g, Game.PS ps, Weapon w, String uid, boolean aim, boolean burst) {
      if (!g.canShoot()) {
         return;
      }

      int[] am = g.ammo.computeIfAbsent(uid, k -> new int[]{w.mag, w.reserve});
      if (ps.reloadingItem != null) {
         // tek tek doldurulan pompalida ates sarjoru keser
         if (!ps.modReload || !SHELLS.containsKey(w.id) || am[0] <= 0) {
            return;
         }

         ps.reloadingItem = null;
      }

      long now = System.currentTimeMillis();
      double perTick = w.rpm / 1200.0;
      boolean shoot;
      long[] br = burst ? BURST.get(w.id) : null;
      if (br != null) {
         if (s.burst == 0) {
            shoot = now >= s.nextBurst - 80L;
            if (shoot) {
               s.burstStart = now;
            }
         } else if (now - s.burstStart > br[1]) {
            s.burst = 0;
            s.burstStart = now;
            shoot = true;
         } else {
            shoot = true;
         }

         if (shoot && ++s.burst >= 3) {
            s.burst = 0;
            s.nextBurst = s.burstStart + br[1];
         }
      } else {
         // hiz siniri: gercek zamana gore dolan kova (paketler ust uste gelirse 3 atis tolerans)
         s.tokens = Math.min(3.0, s.tokens + (now - s.tokensAt) * w.rpm / 60000.0);
         s.tokensAt = now;
         if (w.auto) {
            s.budget = now - s.lastFire > 130L ? 1.0 : Math.min(2.0, s.budget + perTick);
            shoot = s.budget >= 1.0;
            if (shoot) {
               s.budget--;
            }
         } else {
            shoot = true;
         }

         if (!w.auto && w.rpm < 120) {
            // surgulu/pompali: biriktirme yok
            shoot = now >= ps.nextShot - 80L;
         } else if (shoot && s.tokens < 0.9) {
            shoot = false;
         } else if (shoot) {
            s.tokens--;
         }
      }

      s.lastFire = now;
      ps.lastTrigger = now;
      if (!shoot || am[0] <= 0) {
         return;
      }

      am[0]--;
      ps.scoped = aim && w.scope;
      ps.zoom = ps.scoped ? 1 : 0;
      g.fire(p, ps, w);
      ps.scoped = false;
      ps.zoom = 0;
      ps.nextShot = now + w.shotMillis();
      ps.spray++;
   }

   /** Mermi mermi dolduruluyorsa {ilk, sonraki} sn; degilse null. */
   static double[] shells(Weapon w) {
      return w == null ? null : SHELLS.get(w.id);
   }

   private void tick() {
      for (Map.Entry<UUID, Session> e : this.sessions.entrySet()) {
         Session s = e.getValue();
         Player p = Bukkit.getPlayer(e.getKey());
         Game g = this.plugin.gameOf.get(e.getKey());
         s.ammo = g == null ? null : g.ammo;
         if (p == null || !s.on || g == null) {
            s.slowScope = false;
            s.sentUid = null;
            continue;
         }

         ItemStack it = p.getInventory().getItemInMainHand();
         Weapon w = this.plugin.weaponOf(it);
         s.slowScope = slowScope(s, p, w);
         String uid = w != null && w.gun() ? this.plugin.uidOf(it) : null;
         int[] am = uid == null ? null : g.ammo.get(uid);
         Game.PS ps = g.players.get(e.getKey());
         if (am == null) {
            s.sentUid = null;
         } else {
            // F/Q ile sarjor degisirken modun haberi olmaz: sarjoru bos goster ki o arada ates tepmesi oynatmasin
            int mag = ps != null && !ps.modReload && uid.equals(ps.reloadingItem) ? 0 : am[0];
            if (!uid.equals(s.sentUid) || s.sentMag != mag || s.sentReserve != am[1]) {
               boolean first = !uid.equals(s.sentUid);
               s.sentUid = uid;
               s.sentMag = mag;
               s.sentReserve = am[1];
               if (!first || mag != w.mag || am[1] != w.reserve) {
                  this.sendGun(s, p.getInventory().getHeldItemSlot(), w, mag, am[1]);
               }
            }
         }

         if (w != null && w.gun() && ps != null && ps.alive && g.bomb != null && p.isSneaking()) {
            // mod silah elindeyken sag tiki sunucuya yollamiyor: bombaya egilerek bakmak imha sayilir
            org.bukkit.block.Block b = p.getTargetBlockExact(5);
            if (b != null && b.getLocation().equals(g.bomb.getBlock().getLocation())) {
               g.defusePress(p, b);
            }
         }
      }
   }

   private void sendGun(Session s, int slot, Weapon w, int mag, int reserve) {
      ChannelHandlerContext ctx = s.out;
      if (ctx != null) {
         ctx.executor().execute(() -> {
            if (!ctx.isRemoved()) {
               ByteBuf b = ctx.alloc().buffer();
               varint(b, this.idInv);
               varint(b, slot);
               this.writeGun(b, w, mag, reserve);
               ctx.writeAndFlush(b);
            }
         });
      }
   }

   // ------------------------------------------------------------------ paket cevirme
   /** Silah yoksa -1. */
   private int modItem(Weapon w) {
      if (w == null) {
         return -1;
      }

      int i = ORDER.indexOf(w.kind == Weapon.Kind.KNIFE ? "knife" : Game.CC.getOrDefault(w.id, ""));
      return i < 0 ? -1 : this.vanillaItems + i;
   }

   private void writeGun(ByteBuf o, Weapon w, int mag, int reserve) {
      varint(o, 1);
      varint(o, this.modItem(w));
      boolean gun = w.gun();
      varint(o, gun ? 3 : 1);
      varint(o, 0);
      // esyanin kendi hiz degistiricisi kapali: hizi Strike veriyor
      varint(o, this.compAttributes);
      varint(o, 0);
      if (gun) {
         varint(o, this.compDamage);
         varint(o, Math.max(0, Math.min(w.mag, w.mag - mag)));
         // mod yedegi sarjor sayisi olarak gosterir (pompalida mermi)
         varint(o, this.compCustomData);
         byte[] k = "tactical_arsenal_reserve_ammo".getBytes(StandardCharsets.UTF_8);
         o.writeByte(10);
         o.writeByte(3);
         o.writeShort(k.length);
         o.writeBytes(k);
         o.writeInt(SHELLS.containsKey(w.id) ? reserve : (reserve + w.mag - 1) / w.mag);
         o.writeByte(0);
      }
   }

   private final class Outgoing extends ChannelDuplexHandler {
      private final Session s;
      private boolean warned;

      Outgoing(Session s) {
         this.s = s;
      }

      @Override
      public void handlerAdded(ChannelHandlerContext ctx) {
         this.s.out = ctx;
      }

      @Override
      public void handlerRemoved(ChannelHandlerContext ctx) {
         this.s.out = null;
      }

      @Override
      public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
         if (this.s.on && msg instanceof ByteBuf in && in.isReadable()) {
            ByteBuf out = null;
            int start = in.readerIndex();
            try {
               out = this.rewrite(ctx, in);
            } catch (Throwable t) {
               out = null;
               if (!this.warned) {
                  this.warned = true;
                  ModGuns.this.plugin.getLogger().warning("Mod silah paketi cevrilemedi: " + t);
               }
            }

            in.readerIndex(start);
            if (out != null) {
               in.release();
               msg = out;
            }
         }

         super.write(ctx, msg, promise);
      }

      /** Silah iceren paketin cevrilmis kopyasi; silah yoksa null (paket oldugu gibi gider). */
      private ByteBuf rewrite(ChannelHandlerContext ctx, ByteBuf raw) throws Exception {
         int id = varint(raw);
         if (id != idContent && id != idSlot && id != idInv && id != idCursor && id != idEquip && id != idData) {
            return null;
         }

         int start = 0;
         ByteBuf in = (ByteBuf) bufCtor.newInstance(raw.slice(), registryAccess);
         ByteBuf out = ctx.alloc().buffer(raw.readableBytes() + 64);
         boolean ok = false;
         try {
            varint(out, id);
            boolean hit = false;
            if (id == idContent) {
               varint(in);
               varint(in);
               int n = varint(in);
               out.writeBytes(in, start, in.readerIndex() - start);
               for (int i = 0; i <= n; i++) {
                  hit |= this.stack(in, out);
               }
            } else if (id == idSlot || id == idInv || id == idCursor) {
               if (id != idCursor) {
                  varint(in);
               }

               if (id == idSlot) {
                  varint(in);
                  in.readShort();
               }

               out.writeBytes(in, start, in.readerIndex() - start);
               hit = this.stack(in, out);
            } else if (id == idEquip) {
               varint(out, varint(in));
               int slot;
               do {
                  slot = in.readByte();
                  out.writeByte(slot);
                  hit |= this.stack(in, out);
               } while ((slot & 128) != 0);
            } else {
               varint(out, varint(in));
               int key;
               while ((key = in.readUnsignedByte()) != 255) {
                  int from = in.readerIndex();
                  Object v = dataValue.invoke(dataRead.invoke(null, in, key));
                  int end = in.readerIndex();
                  out.writeByte(key);
                  Weapon w = stackClass.isInstance(v) ? this.weapon(v) : null;
                  if (w != null) {
                     in.readerIndex(from);
                     varint(out, varint(in));
                     in.readerIndex(end);
                     this.put(out, w, v);
                     hit = true;
                  } else {
                     out.writeBytes(in, from, end - from);
                  }
               }

               out.writeByte(255);
            }

            ok = hit;
            return hit ? out : null;
         } finally {
            if (!ok) {
               out.release();
            }
         }
      }

      private boolean stack(ByteBuf in, ByteBuf out) throws Exception {
         int from = in.readerIndex();
         Object st = decode.invoke(stackCodec, in);
         Weapon w = this.weapon(st);
         if (w == null) {
            out.writeBytes(in, from, in.readerIndex() - from);
            return false;
         }

         this.put(out, w, st);
         return true;
      }

      private Weapon weapon(Object nms) throws Exception {
         ItemStack it = (ItemStack) mirror.invoke(null, nms);
         Weapon w = plugin.weaponOf(it);
         // market simgesi normal kalir: modun aciklamasi fiyati gizliyor
         return modItem(w) < 0 || plugin.uiOf(it) != null ? null : w;
      }

      private void put(ByteBuf out, Weapon w, Object nms) throws Exception {
         String uid = plugin.uidOf((ItemStack) mirror.invoke(null, nms));
         Map<String, int[]> ammo = this.s.ammo;
         int[] a = uid == null || ammo == null ? null : ammo.get(uid);
         writeGun(out, w, a == null ? w.mag : a[0], a == null ? w.reserve : a[1]);
      }
   }

   /**
    * Envanter tiklamasinda istemci esyanin numarasini geri yollar; modun numarasi sunucuda yok, paket
    * cozulemez ve oyuncu atilirdi. O numaralar gecerli bir esyayla degistirilir (sunucu farki gorup yuvayi yeniler).
    */
   private final class Incoming extends ChannelDuplexHandler {
      @Override
      public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
         if (msg instanceof ByteBuf in && in.isReadable()) {
            int start = in.readerIndex();
            ByteBuf out = null;
            try {
               if (varint(in) == idClick) {
                  out = ctx.alloc().buffer(in.readableBytes() + 16);
                  varint(out, idClick);
                  varint(out, varint(in));
                  varint(out, varint(in));
                  out.writeShort(in.readShort());
                  out.writeByte(in.readByte());
                  varint(out, varint(in));
                  int n = varint(in);
                  varint(out, n);
                  for (int i = 0; i < n; i++) {
                     out.writeShort(in.readShort());
                     this.hashed(in, out);
                  }

                  this.hashed(in, out);
                  out.writeBytes(in);
               }
            } catch (Throwable t) {
               if (out != null) {
                  out.release();
                  out = null;
               }
            }

            in.readerIndex(start);
            if (out != null) {
               in.release();
               msg = out;
            }
         }

         super.channelRead(ctx, msg);
      }

      private void hashed(ByteBuf in, ByteBuf out) {
         boolean some = in.readBoolean();
         out.writeBoolean(some);
         if (some) {
            int item = varint(in);
            varint(out, item >= vanillaItems ? 1 : item);
            varint(out, varint(in));
            int added = varint(in);
            varint(out, added);
            for (int i = 0; i < added; i++) {
               varint(out, varint(in));
               out.writeInt(in.readInt());
            }

            int removed = varint(in);
            varint(out, removed);
            for (int i = 0; i < removed; i++) {
               varint(out, varint(in));
            }
         }
      }
   }

   private static int varint(ByteBuf b) {
      int v = 0;
      for (int i = 0; i < 35; i += 7) {
         int x = b.readByte();
         v |= (x & 127) << i;
         if ((x & 128) == 0) {
            return v;
         }
      }

      throw new IllegalArgumentException("varint");
   }

   private static void varint(ByteBuf b, int v) {
      while ((v & -128) != 0) {
         b.writeByte(v & 127 | 128);
         v >>>= 7;
      }

      b.writeByte(v);
   }
}
