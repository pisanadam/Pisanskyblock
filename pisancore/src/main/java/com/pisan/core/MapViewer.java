package com.pisan.core;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.*;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Etkilesimli dunya haritasi (SHIFT + F ya da /harita). Oyuncunun onunde sadece onun gordugu 4x4 haritalik
 * bir duvar acilir; oyuncunun yeri yanip sonen kirmizi okla gosterilir. Nisangah imlectir: sol tik sec / onayla, F hedef isareti, tekerlek yakinlastirma, SHIFT kapat.
 */
public final class MapViewer implements Listener, CommandExecutor, TabCompleter {

    private static final int N = 4, PX = N * 128, DIST = 4;
    private static final int[] ZOOM = {1, 2, 4};
    private static final long CLICK_GAP = 200, CONFIRM = 6000;

    private static final class Session {
        final Player p; final Location base; final BlockFace dir, right;
        final List<Entity> parts = new ArrayList<>();
        final List<Location> hidden = new ArrayList<>();
        final int[] rgb = new int[PX * PX];
        final short[] prov = new short[PX * PX];
        final int[] version = new int[N * N], drawn = new int[N * N];
        int zoom; double cx, cz;
        Location me;                 // haritadaki yeri, yoksa null
        int mx = -1000, my = -1000;  // yerinin pikseli
        boolean pulse;
        int hover = -1, picked = -1; long pickedAt, lastSwing, ignoreSwing;
        boolean dirty = true;
        String bar = "";
        Session(Player p, Location base, BlockFace dir) {
            this.p = p; this.base = base; this.dir = dir;
            this.right = switch (dir) { case NORTH -> BlockFace.EAST; case EAST -> BlockFace.SOUTH; case SOUTH -> BlockFace.WEST; default -> BlockFace.NORTH; };
            Arrays.fill(version, 1);
        }
        double bpp() { return WorldMap.SIZE / (double) PX / ZOOM[zoom]; }
    }

    private final PisanCore plugin;
    private final MapView[] views = new MapView[N * N];
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final byte[] palette = new byte[1 << 15];
    private final boolean[] known = new boolean[1 << 15];
    private int ticks;

    public MapViewer(PisanCore plugin) { this.plugin = plugin; }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private WorldMap map() { return plugin.worldMap(); }
    private KingdomManager km() { return plugin.kingdoms(); }

    // ======================= kurulum =======================
    @SuppressWarnings("deprecation")
    public void start() {
        // harita kimlikleri saklanir, her acilista yeni map_N.dat uretilmesin
        File f = new File(plugin.getDataFolder(), "map-ids.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        List<Integer> ids = y.getIntegerList("ids"), now = new ArrayList<>();
        for (int i = 0; i < views.length; i++) {
            MapView v = i < ids.size() ? Bukkit.getMap(ids.get(i)) : null;
            if (v == null) v = Bukkit.createMap(plugin.smp().world());
            for (MapRenderer r : new ArrayList<>(v.getRenderers())) v.removeRenderer(r);
            v.setTrackingPosition(false);
            final int tile = i;
            v.addRenderer(new MapRenderer(true) {
                @Override public void render(MapView view, MapCanvas canvas, Player player) { draw(tile, canvas, player); }
            });
            views[i] = v;
            now.add(v.getId());
        }
        if (!now.equals(ids)) { y.set("ids", now); try { y.save(f); } catch (IOException ex) { plugin.getLogger().severe("map-ids.yml: " + ex.getMessage()); } }
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2L, 2L);
    }

    public void shutdown() { for (Session s : new ArrayList<>(sessions.values())) close(s); }

    /** Krallik verisi degisti: acik haritalar yeniden cizilsin. */
    public void dirty() { for (Session s : sessions.values()) s.dirty = true; }

    // ======================= acma / kapama =======================
    private boolean canUse(Player p) {
        return InventoryManager.SMP.equals(plugin.invs().mode(p)) && (plugin.smp().isSmp(p.getWorld()) || plugin.lobbyWorld(p.getWorld()));
    }

    public void open(Player p) {
        Session old = sessions.get(p.getUniqueId());
        if (old != null) { close(old); return; }
        if (!canUse(p)) { p.sendMessage(pre() + "§cHarita sadece SMP'de açılır."); return; }
        if (!map().ready() || views[0] == null) { p.sendMessage(pre() + "§cHarita hazırlanıyor, birazdan tekrar dene."); return; }
        if (plugin.combat().inCombat(p)) { p.sendMessage(pre() + "§cDövüşürken harita açamazsın."); return; }
        if (p.isInsideVehicle() || p.isGliding() || p.isDead() || p.isSleeping()) { p.sendMessage(pre() + "§cHaritayı açmak için ayakta durmalısın."); return; }
        BlockFace d = switch (Math.floorMod(Math.round(p.getLocation().getYaw() / 90f), 4)) { case 0 -> BlockFace.SOUTH; case 1 -> BlockFace.WEST; case 2 -> BlockFace.NORTH; default -> BlockFace.EAST; };
        Location b = p.getLocation().getBlock().getLocation();
        if (b.getBlockY() + N + 1 >= b.getWorld().getMaxHeight() || b.getBlockY() < b.getWorld().getMinHeight()) { p.sendMessage(pre() + "§cBurada harita açılamaz."); return; }
        Session s = new Session(p, b, d);
        s.me = plugin.smp().mapSpot(p);
        if (s.me != null) { s.cx = s.me.getX(); s.cz = s.me.getZ(); }
        sessions.put(p.getUniqueId(), s);

        // onundeki bloklari sadece bu oyuncu icin gizle
        BlockData air = Material.AIR.createBlockData();
        for (int k = 1; k <= DIST; k++) for (int c = -3; c <= 2; c++) for (int h = 0; h <= N; h++) {
            Block x = cell(s, k, c, h);
            if (x.getType().isAir()) continue;
            s.hidden.add(x.getLocation());
            p.sendBlockChange(x.getLocation(), air);
        }
        rebuild(s);
        for (int t = 0; t < N * N; t++) {
            ItemStack it = new ItemStack(Material.FILLED_MAP);
            MapMeta m = (MapMeta) it.getItemMeta();
            m.setMapView(views[t]);
            it.setItemMeta(m);
            Location at = cell(s, DIST, t % N - N / 2, N - 1 - t / N).getLocation();
            s.parts.add(b.getWorld().spawn(at, GlowItemFrame.class, f -> {
                hide(f);
                f.setFixed(true);
                f.setVisible(false);
                f.setFacingDirection(d.getOppositeFace(), true);
                f.setItem(it, false);
            }));
        }
        Location top = cell(s, DIST, 0, N).getLocation();
        top.add(s.right.getModX() < 0 ? 1 : 0, 0.08, s.right.getModZ() < 0 ? 1 : 0);
        top.add(d.getModX() < 0 ? 0.9 : d.getModX() > 0 ? 0.1 : 0, 0, d.getModZ() < 0 ? 0.9 : d.getModZ() > 0 ? 0.1 : 0);
        top.setYaw(yaw(d.getOppositeFace()));
        s.parts.add(b.getWorld().spawn(top, TextDisplay.class, x -> {
            hide(x);
            x.setText("§6§l⚑ PISAN SMP DÜNYA HARİTASI\n§eSol tık §fseç/onayla  §8|  §eF §fhedef işareti  §8|  §eTekerlek §fyakınlaştır  §8|  §eSHIFT §fkapat" + where(s));
            x.setLineWidth(600);
            x.setBrightness(new Display.Brightness(15, 15));
            x.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(0.55f, 0.55f, 0.55f), new AxisAngle4f()));
        }));
        for (Entity e : s.parts) p.showEntity(plugin, e);
        p.setRotation(yaw(d), -5);
        send(s);
        p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1f, 0.8f);
    }

    private String where(Session s) {
        if (s.me == null) return "\n§7Şu an haritadaki dünyada değilsin, yerin gösterilemiyor.";
        String at = s.me.getBlockX() + ", " + s.me.getBlockZ();
        World w = s.p.getWorld();
        return "\n§c▲ SEN §7kırmızı ok §8» §f" + (w.equals(plugin.smp().nether()) ? at + " §7(Nether'dasın, üst dünyadaki karşılığı)"
                : plugin.smp().isSmp(w) ? at : at + " §7(kaldığın yer, /smp)");
    }

    private static void hide(Entity e) { e.setVisibleByDefault(false); e.setPersistent(false); e.setInvulnerable(true); e.setSilent(true); e.setGravity(false); }

    private static float yaw(BlockFace f) { return switch (f) { case SOUTH -> 0; case WEST -> 90; case NORTH -> 180; default -> -90; }; }

    /** Oyuncunun onundeki hucre: k ileri, c saga, h yukari. */
    private static Block cell(Session s, int k, int c, int h) {
        return s.base.getBlock().getRelative(s.dir.getModX() * k + s.right.getModX() * c, h, s.dir.getModZ() * k + s.right.getModZ() * c);
    }

    private void close(Session s) {
        if (sessions.remove(s.p.getUniqueId()) == null) return;
        for (Entity e : s.parts) e.remove();
        if (s.p.isOnline() && s.p.getWorld().equals(s.base.getWorld()))
            for (Location l : s.hidden) if (l.isChunkLoaded()) s.p.sendBlockChange(l, l.getBlock().getBlockData());
    }

    // ======================= imlec =======================
    /** Nisangahin harita uzerindeki pikseli (y * PX + x) ya da -1. */
    private int cursor(Session s) {
        Location e = s.p.getEyeLocation();
        var v = e.getDirection();
        boolean ax = s.dir.getModX() != 0;
        int sign = ax ? s.dir.getModX() : s.dir.getModZ();
        Block c = cell(s, DIST, -N / 2, 0);
        double plane = (ax ? c.getX() : c.getZ()) + (sign > 0 ? 1 - 0.03 : 0.03);
        double comp = ax ? v.getX() : v.getZ();
        if (comp * sign < 0.05) return -1;
        double t = (plane - (ax ? e.getX() : e.getZ())) / comp;
        double along = ax ? e.getZ() + v.getZ() * t : e.getX() + v.getX() * t;
        int rs = ax ? s.right.getModZ() : s.right.getModX();
        double left = (ax ? c.getZ() : c.getX()) + (rs > 0 ? 0 : 1);
        double u = (along - left) * rs / N, w = (s.base.getBlockY() + N - (e.getY() + v.getY() * t)) / N;
        if (u < 0 || w < 0 || u >= 1 || w >= 1) return -1;
        return (int) (w * PX) * PX + (int) (u * PX);
    }

    private void tick() {
        ticks++;
        for (Session s : new ArrayList<>(sessions.values())) {
            Player p = s.p;
            if (!p.isOnline() || !p.getWorld().equals(s.base.getWorld()) || p.getLocation().distanceSquared(s.base.clone().add(0.5, 0, 0.5)) > 4) { close(s); continue; }
            if (s.picked >= 0 && System.currentTimeMillis() - s.pickedAt > CONFIRM) { touch(s, s.picked, -1); s.picked = -1; }
            int c = cursor(s), id = c < 0 ? -1 : s.prov[c];
            if (id != s.hover) { touch(s, s.hover, id); s.hover = id; s.bar = null; }
            if (s.dirty || ticks % 50 == 0) rebuild(s);
            if (ticks % 10 == 0 && s.me != null) { s.pulse = !s.pulse; touchMe(s); }
            send(s);
            if (s.bar == null || ticks % 10 == 0) { s.bar = info(s, id); p.sendActionBar(s.bar); }
        }
    }

    private String info(Session s, int id) {
        if (id < 0) return "§8Haritaya bak";
        KingdomManager.Kingdom o = km().ownerOf(id), k = km().of(s.p.getUniqueId());
        String t = "§f" + map().name(id) + " §7(" + map().centerX(id) + ", " + map().centerZ(id) + ") §8• §7" + map().terrain(id).title + " §e+" + PisanCore.fmt(Math.round(km().income(o, id))) + " §8• ";
        if (o == null) {
            if (km().isSpawn(id)) return t + "§aSpawn";
            BossLands.Land l = plugin.bossLands() == null ? null : plugin.bossLands().byProvince(id);
            if (l != null) return l.el.land() + " §7(" + l.x + ", " + l.z + ") §8• §7Boss: " + l.el.title() + " §8• " + plugin.bossLands().status(l);
            if (k == null) return t + "§7Sahipsiz";
            return t + (s.picked == id ? "§a§lONAY İÇİN TEKRAR TIKLA §6(" : "§7Sahipsiz §6(") + PisanCore.fmt(km().claimCost(k)) + " Coin)";
        }
        String own = o.title() + (o.capital == id ? " §6★" : "");
        if (o == k) return t + "§aSizin " + own;
        if (km().atWar(k, o)) return t + own + " §4⚔ düşman" + (km().capturable(k, o, id) ? " §e- git ve ele geçir" : " §7- içeride");
        return t + own + (s.picked == id ? " §c§lSAVAŞ İLANI: TEKRAR TIKLA" : k != null && k.allies.contains(o.name.toLowerCase(Locale.ROOT)) ? " §bmüttefik" : "");
    }

    private void click(Session s) {
        int id = s.hover;
        if (id < 0) return;
        Player p = s.p;
        KingdomManager.Kingdom o = km().ownerOf(id), k = km().of(p.getUniqueId());
        boolean confirmed = s.picked == id;
        if (!confirmed) {
            String err = o == null ? km().claimError(p, id) : o == k ? null : km().atWar(k, o) ? null : k == null ? "Önce bir krallık kur: /krallik kur <isim> <etiket>" : km().warError(p, o);
            if (err != null) { p.sendMessage(pre() + "§c" + err); p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.6f); }
            if (err != null || o != null && (o == k || km().atWar(k, o))) return;
            touch(s, s.picked, id);
            s.picked = id; s.pickedAt = System.currentTimeMillis(); s.bar = null;
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.2f);
            return;
        }
        touch(s, id, -1);
        s.picked = -1; s.bar = null;
        boolean ok = o == null ? km().claim(p, id) : o != k && km().declareWar(p, o);
        if (ok) p.playSound(p.getLocation(), o == null ? Sound.ENTITY_PLAYER_LEVELUP : Sound.ENTITY_WITHER_SPAWN, 0.7f, 1.2f);
    }

    private void zoom(Session s, int step) {
        int z = Math.max(0, Math.min(ZOOM.length - 1, s.zoom + step)), c = cursor(s);
        if (z == s.zoom) return;
        double b = s.bpp();
        s.zoom = z;
        if (c >= 0) { // imlecin altindaki nokta yerinde kalsin
            double dx = c % PX + 0.5 - PX / 2.0, dz = c / PX + 0.5 - PX / 2.0;
            s.cx += dx * (b - s.bpp()); s.cz += dz * (b - s.bpp());
        }
        s.dirty = true;
        s.p.playSound(s.p.getLocation(), Sound.UI_BUTTON_CLICK, 0.3f, step > 0 ? 1.6f : 1.0f);
    }

    // ======================= cizim =======================
    /** a ya da b bolgesini iceren haritalari yeniden cizilecek olarak isaretler. */
    private void touch(Session s, int a, int b) {
        boolean[] hit = new boolean[N * N];
        for (int i = 0; i < s.prov.length; i++) { int v = s.prov[i]; if (v >= 0 && (v == a || v == b)) hit[i / PX / 128 * N + i % PX / 128] = true; }
        for (int t = 0; t < hit.length; t++) if (hit[t]) s.version[t]++;
    }

    private static final int RING = 15;

    /** Yer isaretinin halkasinin degdigi haritalari yeniler. */
    private static void touchMe(Session s) {
        for (int t = 0; t < N * N; t++) {
            int x = t % N * 128, y = t / N * 128;
            if (s.mx + RING >= x && s.mx - RING < x + 128 && s.my + RING >= y && s.my - RING < y + 128) s.version[t]++;
        }
    }

    /** Yer isaretinin yanip sonen halkasi; halka degilse -1. */
    private static int ring(Session s, int x, int y) {
        int dx = x - s.mx, dy = y - s.my, d = dx * dx + dy * dy;
        if (d > RING * RING || d < (RING - 3) * (RING - 3)) return -1;
        return s.pulse ? 0xff0000 : 0xffffff;
    }

    private void send(Session s) { for (int t = 0; t < N * N; t++) if (s.version[t] != s.drawn[t]) s.p.sendMap(views[t]); }

    @SuppressWarnings("deprecation")
    private void draw(int tile, MapCanvas canvas, Player player) {
        Session s = sessions.get(player.getUniqueId());
        if (s == null || s.version[tile] == s.drawn[tile]) return;
        s.drawn[tile] = s.version[tile];
        int ox = tile % N * 128, oy = tile / N * 128;
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int i = (oy + y) * PX + ox + x, c = s.rgb[i], id = s.prov[i];
            if (id >= 0 && (id == s.hover || id == s.picked)) c = blend(c, id == s.picked ? 0xffe000 : 0xffffff, 0.4);
            int r = ring(s, ox + x, oy + y);
            canvas.setPixel(x, y, index(r < 0 ? c : r));
        }
    }

    @SuppressWarnings({"deprecation", "removal"})
    private byte index(int rgb) {
        int k = (rgb >> 19 & 31) << 10 | (rgb >> 11 & 31) << 5 | rgb >> 3 & 31;
        if (!known[k]) {
            palette[k] = MapPalette.matchColor((k >> 10 & 31) * 255 / 31, (k >> 5 & 31) * 255 / 31, (k & 31) * 255 / 31);
            known[k] = true;
        }
        return palette[k];
    }

    private static int blend(int a, int b, double t) {
        int r = (int) ((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t), g = (int) ((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t), c = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | c;
    }

    private void rebuild(Session s) {
        s.dirty = false;
        int[] before = s.rgb.clone(); short[] beforeProv = s.prov.clone();
        double b = s.bpp(), lim = WorldMap.HALF - PX / 2.0 * b;
        s.cx = Math.max(-lim, Math.min(lim, s.cx)); s.cz = Math.max(-lim, Math.min(lim, s.cz));
        double x0 = s.cx - PX / 2.0 * b, z0 = s.cz - PX / 2.0 * b;
        int[] img = map().image();
        KingdomManager.Kingdom me = km().of(s.p.getUniqueId());
        for (int y = 0; y < PX; y++) for (int x = 0; x < PX; x++)
            s.prov[y * PX + x] = (short) map().provinceAt((int) Math.floor(x0 + (x + 0.5) * b), (int) Math.floor(z0 + (y + 0.5) * b));
        double k = WorldMap.RES / (double) WorldMap.SIZE;
        for (int y = 0; y < PX; y++) for (int x = 0; x < PX; x++) {
            int i = y * PX + x, id = s.prov[i];
            int tx = Math.max(0, Math.min(WorldMap.RES - 1, (int) ((x0 + (x + 0.5) * b + WorldMap.HALF) * k))), ty = Math.max(0, Math.min(WorldMap.RES - 1, (int) ((z0 + (y + 0.5) * b + WorldMap.HALF) * k)));
            int c = img == null ? 0xd8c8a0 : img[ty * WorldMap.RES + tx];
            if (id < 0) { s.rgb[i] = 0x202020; continue; }
            KingdomManager.Kingdom o = km().ownerOf(id);
            boolean edge = false, line = false, thick = false;
            for (int n = 0; n < 4; n++) {
                int nx = x + (n == 0 ? 1 : n == 1 ? -1 : 0), ny = y + (n == 2 ? 1 : n == 3 ? -1 : 0);
                if (nx < 0 || ny < 0 || nx >= PX || ny >= PX) continue;
                int q = s.prov[ny * PX + nx];
                if (q == id) continue;
                if (n == 0 || n == 2) { line = true; if (WorldMap.base(q) != WorldMap.base(id)) thick = true; }
                if (km().ownerOf(q) != o) edge = true;
            }
            if (o != null) c = edge ? WorldMap.scale(o.color().rgb(), 0.55) : blend(c, o.color().rgb(), 0.62);
            if (line && !edge) c = WorldMap.scale(c, thick ? 0.72 : s.zoom == 0 ? 0.93 : 0.86); // ince: ayni buyuk bolgenin parcalari arasi
            if (km().isSpawn(id)) c = blend(c, 0xffffff, 0.45);
            BossLands.Land l = plugin.bossLands() == null ? null : plugin.bossLands().byProvince(id);
            if (l != null) { boolean rim = false; // kendi rengiyle cerceve + capraz tarama
                for (int n = 0; n < 4; n++) { int nx = x + (n == 0 ? 1 : n == 1 ? -1 : 0), ny = y + (n == 2 ? 1 : n == 3 ? -1 : 0); if (nx >= 0 && ny >= 0 && nx < PX && ny < PX && WorldMap.base(s.prov[ny * PX + nx]) != WorldMap.base(id)) rim = true; }
                int w = s.zoom == 0 ? 4 : 6; c = rim ? WorldMap.scale(l.el.rgb, .35) : (x + y) % w < w / 2 ? l.el.rgb : WorldMap.scale(l.el.rgb, .5); }
            if (me != null && me.marks.contains(id) && (x + y) % 6 < 2) c = 0xffd400;
            s.rgb[i] = c;
        }
        for (KingdomManager.Kingdom o : km().kingdoms()) {
            if (o.capital < 0) continue;
            int px = (int) ((map().centerX(o.capital) - x0) / b), py = (int) ((map().centerZ(o.capital) - z0) / b);
            diamond(s, px, py, 4, 0x000000); diamond(s, px, py, 3, 0xffd700);
            text(s, s.zoom == 0 ? o.tag : o.name, px, py + 6);
        }
        if (plugin.bossLands() != null) for (BossLands.Element el : BossLands.Element.values()) {
            BossLands.Land l = plugin.bossLands().land(el); if (l == null) continue;
            int px = (int) ((l.x - x0) / b), py = (int) ((l.z - z0) / b);
            if (s.zoom == 0) { for (int y = 0; y < MINI.length; y++) for (int x = 0; x < 5; x++) if (MINI[y].charAt(x) != '.') set(s, px + x - 2, py + y - 2, MINI[y].charAt(x) == '#' ? 0x101010 : 0xffffff); continue; }
            skull(s, px, py - 1, l.el.rgb);
            text(s, l.el.place, px, py + 7);
        }
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (!o.getWorld().getName().equals(SmpManager.WORLD) || o == s.p || me == null || !me.members.contains(o.getUniqueId())) continue;
            int px = (int) ((o.getLocation().getX() - x0) / b), py = (int) ((o.getLocation().getZ() - z0) / b);
            diamond(s, px, py, 3, 0xffffff); diamond(s, px, py, 2, 0x0060ff);
        }
        if (s.me != null) {
            s.mx = (int) Math.floor((s.me.getX() - x0) / b); s.my = (int) Math.floor((s.me.getZ() - z0) / b);
            BlockFace d = s.dir;
            int px = Math.max(RING + 2, Math.min(PX - RING - 3, s.mx)), py = Math.max(RING + 2, Math.min(PX - RING - 3, s.my));
            if (s.mx < 0 || s.my < 0 || s.mx >= PX || s.my >= PX) { // yakinlastirinca ekran disinda: kenarda yonunu goster, halka yok
                int ox = s.mx - px, oy = s.my - py;
                d = Math.abs(ox) > Math.abs(oy) ? (ox > 0 ? BlockFace.EAST : BlockFace.WEST) : oy > 0 ? BlockFace.SOUTH : BlockFace.NORTH;
                s.mx = s.my = -1000;
            } else { px = s.mx; py = s.my; }
            arrow(s, px, py, d, 10, 0xffffff); arrow(s, px, py, d, 8, 0xe00000);
            text(s, "SEN", Math.max(12, Math.min(PX - 12, px)), py + RING + 10 < PX ? py + RING + 2 : py - RING - 9);
        }
        for (int i = 0; i < s.rgb.length; i++) if (s.rgb[i] != before[i] || s.prov[i] != beforeProv[i]) {
            int t = i / PX / 128 * N + i % PX / 128;
            s.version[t]++;
            i += 127 - i % 128; // bu haritanin satirinin kalani atlanabilir
        }
    }

    private static void set(Session s, int x, int y, int c) { if (x >= 0 && y >= 0 && x < PX && y < PX) s.rgb[y * PX + x] = c; }

    private static void diamond(Session s, int cx, int cy, int r, int c) {
        for (int y = -r; y <= r; y++) for (int x = -r + Math.abs(y); x <= r - Math.abs(y); x++) set(s, cx + x, cy + y, c);
    }

    private static final String[] MINI = {".ooo.", "o#o#o", "ooooo", ".o#o."};
    private static final String[] SKULL = {"..#######..", ".#ooooooo#.", "#ooooooooo#", "#o##ooo##o#", "#o##ooo##o#", "#oooo#oooo#", ".#ooooooo#.", "..#o#o#o#..", "..#######.."};
    /** Boss topraginin ortasindaki kafatasi. */
    private static void skull(Session s, int cx, int cy, int rgb) {
        for (int y = 0; y < SKULL.length; y++) for (int x = 0; x < 11; x++) { char k = SKULL[y].charAt(x); if (k != '.') set(s, cx + x - 5, cy + y - 4, k == '#' ? 0x101010 : blend(rgb, 0xffffff, .75)); }
    }

    /** Baktigi yone donuk ok; r yari boy. */
    private static void arrow(Session s, int cx, int cy, BlockFace d, int r, int c) {
        for (int f = -r; f <= r; f++) {                 // f: ucta r, kuyrukta -r
            int half = (r - f) / 2, notch = f < -r / 2 ? -r / 2 - f : 0;
            for (int w = -half; w <= half; w++) {
                if (Math.abs(w) < notch) continue;
                set(s, cx + d.getModX() * f - d.getModZ() * w, cy + d.getModZ() * f + d.getModX() * w, c);
            }
        }
    }

    /** Dis cizgili, yatay ortali yazi. Harita yazi tipinde Turkce harf olmadigi icin sadelestirilir. */
    private static void text(Session s, String str, int cx, int y) {
        String t = java.text.Normalizer.normalize(str.replace('ı', 'i'), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^A-Za-z0-9_ ]", "");
        if (t.isEmpty()) return;
        int x0 = cx - MinecraftFont.Font.getWidth(t) / 2;
        for (int pass = 0; pass < 2; pass++) {
            int x = x0;
            for (char ch : t.toCharArray()) {
                MapFont.CharacterSprite sp = MinecraftFont.Font.getChar(ch);
                if (sp == null) continue;
                for (int r = 0; r < sp.getHeight(); r++) for (int c = 0; c < sp.getWidth(); c++) if (sp.get(r, c)) {
                    if (pass == 1) set(s, x + c, y + r, 0xffffff);
                    else for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) set(s, x + c + dx, y + r + dy, 0x101010);
                }
                x += sp.getWidth() + 1;
            }
        }
    }

    // ======================= girdiler =======================
    private Session of(Player p) { return sessions.get(p.getUniqueId()); }

    @EventHandler(priority = EventPriority.LOW)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        Session s = of(p);
        if (s != null) { e.setCancelled(true); if (s.hover >= 0) km().toggleMark(p, s.hover); return; }
        if (!p.isSneaking() || !canUse(p)) return;
        e.setCancelled(true);
        open(p);
    }

    @EventHandler
    public void onSwing(PlayerAnimationEvent e) {
        Session s = of(e.getPlayer());
        if (s == null) return;
        long now = System.currentTimeMillis(), gap = now - s.lastSwing;
        s.lastSwing = now;
        if (gap >= CLICK_GAP && now >= s.ignoreSwing) click(s); // basili tutma tek tik sayilir
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) { Session s = of(e.getPlayer()); if (s != null && e.isSneaking()) close(s); }

    @EventHandler(priority = EventPriority.LOW)
    public void onScroll(PlayerItemHeldEvent e) {
        Session s = of(e.getPlayer());
        if (s == null) return;
        e.setCancelled(true);
        zoom(s, Math.floorMod(e.getNewSlot() - e.getPreviousSlot(), 9) <= 4 ? -1 : 1);
    }

    @EventHandler(priority = EventPriority.LOWEST) public void onInteract(PlayerInteractEvent e) { if (of(e.getPlayer()) != null) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void onEntity(PlayerInteractEntityEvent e) { if (of(e.getPlayer()) != null) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void onBreak(BlockBreakEvent e) { if (of(e.getPlayer()) != null) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.LOWEST) public void onDig(BlockDamageEvent e) { if (of(e.getPlayer()) != null) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent e) {
        Session s = of(e.getPlayer());
        if (s != null) { e.setCancelled(true); s.ignoreSwing = System.currentTimeMillis() + 300; }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onHit(EntityDamageByEntityEvent e) { if (e.getDamager() instanceof Player p && of(p) != null) e.setCancelled(true); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent e) { if (e.getEntity() instanceof Player p && of(p) != null) close(of(p)); }

    @EventHandler public void onDeath(PlayerDeathEvent e) { Session s = of(e.getEntity()); if (s != null) close(s); }
    @EventHandler(priority = EventPriority.MONITOR) public void onQuit(PlayerQuitEvent e) { Session s = of(e.getPlayer()); if (s != null) close(s); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Session s = of(e.getPlayer());
        if (s != null && (e.getTo().getWorld() != s.base.getWorld() || e.getTo().distanceSquared(s.base) > 9)) close(s);
    }

    // ======================= komut =======================
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Sadece oyuncular."); return true; }
        if (a.length > 0 && a[0].equalsIgnoreCase("png") && p.hasPermission("pisancore.admin")) {
            Session s = of(p);
            boolean tmp = s == null;
            if (tmp) { s = new Session(p, p.getLocation(), BlockFace.NORTH); s.me = plugin.smp().mapSpot(p); rebuild(s); }
            BufferedImage img = new BufferedImage(PX, PX, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < PX; y++) for (int x = 0; x < PX; x++) { int r = ring(s, x, y); img.setRGB(x, y, r < 0 ? s.rgb[y * PX + x] : r); }
            File f = new File(plugin.getDataFolder(), "harita.png");
            try { ImageIO.write(img, "png", f); p.sendMessage(pre() + "§aKaydedildi: §f" + f.getPath()); } catch (IOException ex) { p.sendMessage(pre() + "§c" + ex.getMessage()); }
            return true;
        }
        open(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) { return List.of(); }
}
