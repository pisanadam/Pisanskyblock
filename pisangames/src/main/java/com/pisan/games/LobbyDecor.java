package com.pisan.games;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;
import java.util.function.Supplier;

/**
 * Lobideki 3D sus varliklari (portallar, 3D isimler, logo, fenerler, kristaller) ve durum yazilari.
 *
 * Eskiden yazilar kalici olmayan varliklardi: son oyuncu cikip chunk bosaltilinca siliniyor ve bir daha
 * gelmiyordu ("sunucu isimleri gidiyor"). Simdi lobi chunk'lari eklenti bileti ile hep yuklu tutulur,
 * her varlik bir tanimdan uretilir ve 2 saniyede bir kontrol edilip eksilen yeniden konur.
 *
 * 3D modeller (item_model) 1.21.4+ istemci ve lobi kaynak paketi ister; daha eski istemcilere 3D
 * varliklar gizlenir, onlar yerine duz yazili isimler gosterilir.
 */
public final class LobbyDecor {
    public static final String TAG = "pisangames";
    public static final int MODEL_PROTOCOL = 769; // 1.21.4: item_model bileseni
    public static final double SIGN_RING = 7.0;
    public static final double PORTAL_RING = 11.0, PORTAL_STEP = 26.0, FRAME_SCALE = 1.5f;

    /** Portal tetik alani (oyuncu buraya yururse o oyuna gider). */
    public record Portal(String key, Location center, Vector normal) {}

    private record Spec(String id, Supplier<Entity> spawner, boolean modern) {}

    private final PisanGames plugin;
    private final List<Spec> specs = new ArrayList<>();
    private final Map<String, Entity> live = new HashMap<>();
    private final List<Portal> portals = new ArrayList<>();
    private final Map<String, TextDisplay> statusLabels = new HashMap<>();
    private final Set<Long> tickets = new HashSet<>();
    private Location spawn;
    private int tick;

    public LobbyDecor(PisanGames plugin) { this.plugin = plugin; }

    public List<Portal> portals() { return portals; }

    /** Lobi merkezine gore tum sus tanimlarini kurar ve varliklari uretir. */
    public void setup(Location spawn) {
        clear();
        this.spawn = spawn.clone();
        World w = spawn.getWorld();
        int cx = spawn.getBlockX(), cz = spawn.getBlockZ();
        double floor = spawn.getBlockY();          // zeminin ust yuzeyi
        double ox = cx + 0.5, oz = cz + 0.5;

        // lobi chunk'larini yuklu tut: varliklar bosalinca silinmesin
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            int chx = (cx >> 4) + x, chz = (cz >> 4) + z;
            w.addPluginChunkTicket(chx, chz, plugin);
            tickets.add(((long) chx << 32) ^ (chz & 0xffffffffL));
        }
        // eski surumlerden kalan yazilari temizle
        for (Entity e : w.getNearbyEntities(spawn, 48, 40, 48))
            if (e.getScoreboardTags().contains(TAG) || e instanceof TextDisplay) e.remove();

        List<GameServer> list = plugin.topServers();
        int n = list.size();
        for (int i = 0; i < n; i++) {
            GameServer gs = list.get(i);
            double a = Math.toRadians((i - (n - 1) / 2.0) * (n > 6 ? 23.0 : PORTAL_STEP));
            double px = ox + Math.sin(a) * PORTAL_RING, pz = oz - Math.cos(a) * PORTAL_RING;
            Vector toSpawn = new Vector(ox - px, 0, oz - pz).normalize();
            float yaw = yawOf(toSpawn);
            Location base = new Location(w, px, floor, pz, yaw, 0);
            portals.add(new Portal(gs.key(), base.clone(), toSpawn));
            String k = gs.key();
            // cerceve: model y=-16 tabani -> merkez tabandan 24/16*olcek yukarida
            double frameY = floor + 24 / 16.0 * FRAME_SCALE;
            add("portal_" + k, () -> model(base.clone().add(0, frameY - floor, 0), "portal_" + k, (float) FRAME_SCALE, yaw), true);
            add("name_" + k, () -> model(base.clone().add(0, 5.85, 0), "name_" + k, 1.3f, yaw), true);
            float iconScale = switch (k) { case "sfleague" -> 1.1f; case "skyblock", "skywars" -> 0.85f; case "pvp" -> 1.1f; case "bedwars" -> 1.05f; case "arcade" -> 0.95f; default -> 1.0f; };
            double iconY = switch (k) { case "pvp" -> 8.4; case "skyblock" -> 8.3; default -> 7.9; };
            add("icon_" + k, () -> model(base.clone().add(0, iconY, 0), "icon_" + k, iconScale, yaw), true);
            add("status_" + k, () -> {
                TextDisplay td = label(base.clone().add(0, 4.85, 0), statusText(k), 1.35f);
                td.setRotation(yaw, 0);
                td.setBillboard(Display.Billboard.FIXED);
                statusLabels.put(k, td);
                return td;
            }, false);
            // yon tabelasi: dogus noktasindan portala giden yolun ustunde, oyuncuya donuk
            Location signAt = new Location(w, ox + Math.sin(a) * SIGN_RING, floor + 1.9, oz - Math.cos(a) * SIGN_RING);
            add("sign_" + k, () -> sign(signAt, gs, yaw), false);
            // tarayici istemcisi yaziyi noktadan asagi dogru cizer: ayni tabela satir sayisi kadar yukarida
            int lines = 1 + gs.signComponents().size() + plugin.children(k).size();
            add("websign_" + k, () -> {
                TextDisplay td = sign(signAt.clone().add(0, 0.28 * lines + 0.1, 0), gs, yaw);
                td.setBillboard(Display.Billboard.CENTER);
                td.setVisibleByDefault(false);
                return td;
            }, false);
            // eski istemciler icin duz isim
            add("legacy_" + k, () -> {
                TextDisplay td = label(base.clone().add(0, 3.2, 0),
                        gs.displayName().appendNewline().append(Component.text("Portala gir!", NamedTextColor.GRAY)), 1.2f);
                td.setVisibleByDefault(false);
                return td;
            }, false);
        }
        // logo
        Location logo = new Location(w, ox, floor + 18.0, oz - 19.0, 0, 0);
        add("logo", () -> model(logo, "logo", 4.2f, 0), true);
        add("legacy_logo", () -> {
            TextDisplay td = label(new Location(w, ox, floor + 7.5, oz - 12.5),
                    Component.text("✦ PISAN GAMES ✦", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD), 3f);
            td.setVisibleByDefault(false);
            return td;
        }, false);
        // fenerler (cemberin kenarinda, portallarin arkasi haric)
        for (int deg = 0; deg < 360; deg += 45) {
            if (deg > 300 || deg < 60) continue; // kuzey yayinda portallar var
            double a = Math.toRadians(deg);
            Location l = new Location(w, ox + Math.sin(a) * 14.5, floor + 24 / 16.0 * 1.4, oz - Math.cos(a) * 14.5);
            add("lamp_" + deg, () -> model(l, "lamp", 1.4f, 0), true);
        }
        // donen kristaller
        String[] cr = {"pvp", "skyblock", "sfleague", "strike"};
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(new int[]{-100, 100, 150, -150}[i]);
            Location l = new Location(w, ox + Math.sin(a) * 9.5, floor + 2.6, oz - Math.cos(a) * 9.5);
            String model = "crystal_" + cr[i];
            add("crystal_" + i, () -> model(l, model, 1.0f, 0), true);
        }
        Location top = new Location(w, ox, floor + 24.0, oz - 19.0);
        add("crystal_logo", () -> model(top, "crystal_logo", 2.2f, 0), true);

        for (Spec s : specs) spawnSpec(s);
    }

    public void clear() {
        for (Entity e : live.values()) if (e != null && e.isValid()) e.remove();
        live.clear(); specs.clear(); portals.clear(); statusLabels.clear();
        if (spawn != null) for (long t : tickets) spawn.getWorld().removePluginChunkTicket((int) (t >> 32), (int) t, plugin);
        tickets.clear();
    }

    private void add(String id, Supplier<Entity> sp, boolean modern) { specs.add(new Spec(id, sp, modern)); }

    private void spawnSpec(Spec s) {
        Entity e = s.spawner().get();
        e.addScoreboardTag(TAG);
        e.setPersistent(false);
        live.put(s.id(), e);
        for (Player p : Bukkit.getOnlinePlayers()) applyVisibility(p, s.id(), e);
    }

    /** Her 2 saniyede: eksilen varliklari yeniden kur, kristalleri dondur, durum yazilarini yenile. */
    public void tick() {
        if (spawn == null) return;
        tick++;
        for (Spec s : specs) {
            Entity e = live.get(s.id());
            if (e == null || !e.isValid()) spawnSpec(s);
        }
        for (var en : live.entrySet()) {
            if ((en.getKey().startsWith("crystal") || en.getKey().startsWith("icon_")) && en.getValue() instanceof ItemDisplay d) {
                Transformation t = d.getTransformation();
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(40);
                // top donmez (isigi modele islenmis, hep on yuzu gorunsun); sadece suzulur
                float ang = en.getKey().equals("icon_sfleague") ? 0f : (float) Math.toRadians((tick % 4) * 90 + 90);
                float bob = (tick % 2 == 0) ? 0.15f : -0.15f;
                d.setTransformation(new Transformation(new Vector3f(0, bob, 0), new Quaternionf().rotationY(ang), t.getScale(), new Quaternionf()));
            }
        }
        for (var en : statusLabels.entrySet()) if (en.getValue().isValid()) en.getValue().text(statusText(en.getKey()));
    }

    /** Tarayici/APK istemcisi (minecraft-web-client) 3D item modellerini cizemez: duz yazilari gorur. */
    public static boolean webClient(Player p) {
        String b = p.getClientBrandName();
        if (b == null) return false;
        b = b.toLowerCase(java.util.Locale.ROOT);
        return b.contains("pisan-web") || b.contains("web-client");
    }

    /** Oyuncunun surumune gore 3D (yeni) ya da duz (eski) varliklari gosterir. */
    public void applyVisibility(Player p) { for (var en : live.entrySet()) applyVisibility(p, en.getKey(), en.getValue()); }

    private void applyVisibility(Player p, String id, Entity e) {
        boolean modern = Auth.protocol(p.getUniqueId()) >= MODEL_PROTOCOL && !webClient(p) && !LobbyPack.NO_PACK.contains(p.getUniqueId());
        boolean is3d = specs.stream().anyMatch(s -> s.id().equals(id) && s.modern());
        if (id.startsWith("websign_")) { if (webClient(p)) p.showEntity(plugin, e); else p.hideEntity(plugin, e); return; }
        if (id.startsWith("sign_")) { if (webClient(p)) p.hideEntity(plugin, e); else p.showEntity(plugin, e); return; }
        if (id.startsWith("legacy_")) { if (modern) p.hideEntity(plugin, e); else p.showEntity(plugin, e); }
        else if (is3d) { if (modern) p.showEntity(plugin, e); else p.hideEntity(plugin, e); }
    }

    private Component statusText(String key) {
        ExarotonClient.ServerInfo st = plugin.status(key);
        if (st == null) return Component.text("● …", NamedTextColor.GRAY);
        if (st.status() == ExarotonClient.ONLINE)
            return Component.text("● ", NamedTextColor.GREEN).append(Component.text("AÇIK", NamedTextColor.GREEN, TextDecoration.BOLD))
                    .append(Component.text("  " + st.players() + " oyuncu", NamedTextColor.WHITE));
        if (st.status() == ExarotonClient.STARTING || st.status() == ExarotonClient.LOADING || st.status() == ExarotonClient.PREPARING)
            return Component.text("◐ Açılıyor…", NamedTextColor.YELLOW, TextDecoration.BOLD);
        return Component.text("☾ ", NamedTextColor.GOLD).append(Component.text("Uyuyor", NamedTextColor.GOLD, TextDecoration.BOLD))
                .append(Component.text("  girince açılır", NamedTextColor.GRAY));
    }

    /** Yon tabelasi: "▲ Oyun adi" + alt satirlarda o portalda neler oldugu. Tum istemciler gorur. */
    private TextDisplay sign(Location l, GameServer gs, float yaw) {
        // kisa baslik ("Pisan " onekini at): tabelalar yan yana sigsin
        String title = gs.name().replaceFirst("(?i)^((?:&[0-9a-fk-or])*)pisan ", "$1");
        Component text = Component.text("▲ ", NamedTextColor.YELLOW, TextDecoration.BOLD)
                .append(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacyAmpersand().deserialize(title));
        for (Component c : gs.signComponents()) text = text.appendNewline().append(c.colorIfAbsent(NamedTextColor.GRAY));
        for (GameServer kid : plugin.children(gs.key()))
            text = text.appendNewline().append(Component.text("• ", NamedTextColor.DARK_GRAY)).append(kid.displayName().decoration(TextDecoration.BOLD, false));
        TextDisplay td = label(l, text, 1.0f);
        td.setRotation(yaw, 0);
        td.setBillboard(Display.Billboard.FIXED);
        td.setBackgroundColor(Color.fromARGB(150, 12, 6, 20));
        td.setLineWidth(125);
        return td;
    }

    private ItemDisplay model(Location l, String model, float scale, float yaw) {
        Location loc = l.clone();
        // ItemDisplay modeli varlik yonune gore 180 derece donuk cizer: on yuz (+z) icin yaw'a 180 ekle
        loc.setYaw(yaw + 180f); loc.setPitch(0);
        return l.getWorld().spawn(loc, ItemDisplay.class, d -> {
            ItemStack it = new ItemStack(Material.PAPER);
            it.editMeta(m -> m.setItemModel(new NamespacedKey("pisangames", model)));
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(4f);
            d.setPersistent(false);
        });
    }

    private TextDisplay label(Location l, Component text, float scale) {
        return l.getWorld().spawn(l, TextDisplay.class, td -> {
            td.text(text);
            td.setBillboard(Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            td.setBrightness(new Display.Brightness(15, 15));
            td.setViewRange(4f);
            td.setPersistent(false);
            td.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
    }

    /** Bukkit yaw'i: 0 = +z (guney). Modelin on yuzu (+z) bu yone bakar. */
    static float yawOf(Vector dir) { return (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ())); }
}
