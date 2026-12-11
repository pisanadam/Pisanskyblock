package com.pisan.games;

import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.resource.ResourcePackStatus;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.net.URI;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Zorunlu lobi kaynak paketi (3D portallar, 3D yazilar, blok dokulari). Giris penceresinden sonra,
 * oyuncu daha dunyaya girmeden (yapilandirma asamasinda) gonderilir ve yuklenmesi beklenir; reddeden
 * oyuncu lobiye alinmaz; indiremeyen oyuncu duz yazili lobiye alinir. 1.21.4'ten eski istemciler 3D modelleri gosteremedigi icin
 * onlara gonderilmez (lobi onlara duz yazilarla gorunur).
 */
public final class LobbyPack implements Listener {
    private final PisanGames plugin;

    /** Paketi indiremeyen oyuncular: lobiye alinir ama 3D yerine duz yazilari gorur. */
    public static final java.util.Set<UUID> NO_PACK = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public LobbyPack(PisanGames plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGH)
    public void onConfigure(AsyncPlayerConnectionConfigureEvent e) {
        PlayerConfigurationConnection conn = e.getConnection();
        UUID id = conn.getProfile().getId();
        String name = conn.getProfile().getName();
        if (id == null || name == null || !conn.isConnected() || name.equals(plugin.probeName())) return;
        String url = plugin.getConfig().getString("resource-pack.url", "");
        String sha1 = plugin.getConfig().getString("resource-pack.sha1", "");
        NO_PACK.remove(id);
        if (url.isBlank() || Auth.protocol(id) < LobbyDecor.MODEL_PROTOCOL) return;
        boolean required = plugin.getConfig().getBoolean("resource-pack.required", true);

        java.util.List<String> urls = new java.util.ArrayList<>();
        // once oyun sunucusunun kendisi (PackHttp): oyuncu buraya zaten baglanabiliyor
        // tarayici/APK istemcisi http:// adresinden (CORS/karisik icerik) indiremiyor ama "yuklendi" diyor:
        // sadece markasi bilinen, web olmayan istemcilere
        String self = plugin.selfPackUrl();
        String brand = conn.getClientBrandName();
        // istemci markasini yapilandirmanin hemen basinda yollar; kisa bir sure bekle
        for (int i = 0; brand == null && i < 15 && conn.isConnected(); i++) {
            try { Thread.sleep(100); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); break; }
            brand = conn.getClientBrandName();
        }
        boolean web = brand == null || brand.toLowerCase(java.util.Locale.ROOT).matches(".*(pisan-web|web-client).*");
        if (!self.isBlank() && !web) urls.add(self);
        plugin.getLogger().info(name + " lobi paketi gonderiliyor (protokol " + Auth.protocol(id) + ", istemci " + brand + ")");
        urls.add(url);
        urls.addAll(plugin.getConfig().getStringList("resource-pack.fallback-urls"));
        int answerWait = plugin.getConfig().getInt("resource-pack.answer-seconds", 10);
        int loadWait = plugin.getConfig().getInt("resource-pack.load-seconds", 120);

        ResourcePackStatus st = ResourcePackStatus.FAILED_DOWNLOAD;
        // eski/takili kalmis sunucu paketlerini temizle, sonra paketi yeniden gonder
        conn.getAudience().clearResourcePacks();
        for (int i = 0; i < urls.size() && conn.isConnected(); i++) {
            st = sendAndWait(conn, name, urls.get(i), sha1, required, answerWait, loadWait);
            // istemci hic cevap vermediyse (null) baska adres denemek bosuna: oyunda tekrar sorulur
            if (st == null || st == ResourcePackStatus.SUCCESSFULLY_LOADED || st == ResourcePackStatus.DECLINED) break;
        }
        if (st == ResourcePackStatus.SUCCESSFULLY_LOADED) return;
        plugin.getLogger().info(name + " lobi paketi olmadan giriyor: " + (st == null ? "cevap yok" : st));
        if (st == ResourcePackStatus.DECLINED && required && conn.isConnected()) {
            conn.disconnect(Component.text("Pisan Games lobisi 3D kaynak paketi ister.\n\n", NamedTextColor.RED)
                    .append(Component.text("Sunucu listesinde Pisan Games → Düzenle → Kaynak Paketleri: Açık yap, sonra tekrar gir.", NamedTextColor.WHITE)));
            return;
        }
        // Indirme hatasi/zaman asimi: oyuncuyu bekletip atmak yerine duz yazili lobiye al.
        NO_PACK.add(id);
    }

    /** Paketsiz giren oyuncuya paketi oyun icinde (istege bagli) tekrar sorar. */
    @EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent e) {
        org.bukkit.entity.Player p = e.getPlayer();
        if (!NO_PACK.contains(p.getUniqueId()) || LobbyDecor.webClient(p)) return;
        String url = plugin.selfPackUrl();
        if (url.isBlank()) url = plugin.getConfig().getString("resource-pack.url", "");
        String sha1 = plugin.getConfig().getString("resource-pack.sha1", "");
        if (url.isBlank()) return;
        final String packUrl = url;
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            p.sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                    .packs(ResourcePackInfo.resourcePackInfo(
                            UUID.nameUUIDFromBytes(("pisangames-lobby-" + sha1).getBytes()), URI.create(packUrl), sha1))
                    .required(false).replace(true)
                    .prompt(Component.text("PISAN GAMES", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD)
                            .append(Component.text(" 3D lobi paketini yüklemek ister misin? (portallar, 3D yazılar)", NamedTextColor.WHITE))));
        }, 40L);
    }

    @EventHandler
    public void onStatus(org.bukkit.event.player.PlayerResourcePackStatusEvent e) {
        org.bukkit.entity.Player p = e.getPlayer();
        String sha1 = plugin.getConfig().getString("resource-pack.sha1", "");
        if (!e.getID().equals(UUID.nameUUIDFromBytes(("pisangames-lobby-" + sha1).getBytes()))) return;
        plugin.getLogger().info(p.getName() + " oyun ici paket " + e.getStatus());
        if (e.getStatus() == org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED
                && NO_PACK.remove(p.getUniqueId())) plugin.decor().applyVisibility(p);
    }

    /**
     * Paketi gonderir. Istemci {@code answerWait} saniye icinde hic cevap vermezse vazgecer; kabul
     * edip indirmeye/yuklemeye baslamissa (yavas bilgisayar) {@code loadWait} saniyeye kadar bekler.
     */
    private ResourcePackStatus sendAndWait(PlayerConfigurationConnection conn, String name, String url, String sha1,
                                           boolean required, int answerWait, int loadWait) {
        java.util.concurrent.BlockingQueue<ResourcePackStatus> q = new java.util.concurrent.LinkedBlockingQueue<>();
        ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(
                UUID.nameUUIDFromBytes(("pisangames-lobby-" + sha1).getBytes()), URI.create(url), sha1);
        long t0 = System.currentTimeMillis();
        conn.getAudience().sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                .packs(info)
                .required(required)
                .replace(true)
                .prompt(Component.text("PISAN GAMES", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD)
                        .append(Component.text(" 3D lobi paketi gerekli (portallar, 3D yazılar, bloklar).", NamedTextColor.WHITE)))
                .callback((uuid, status, audience) -> q.add(status)));
        long deadline = t0 + answerWait * 1000L;
        boolean answered = false, accepted = false, downloaded = false;
        int downloadWait = plugin.getConfig().getInt("resource-pack.download-seconds", 12);
        while (conn.isConnected()) {
            long left = deadline - System.currentTimeMillis();
            if (left <= 0) break;
            ResourcePackStatus s;
            try { s = q.poll(Math.min(left, 1000), TimeUnit.MILLISECONDS); }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); break; }
            if (s == null) continue;
            plugin.getLogger().info(name + " paket " + s + " (" + (System.currentTimeMillis() - t0) / 100 / 10.0 + " sn) " + host(url));
            if (!s.intermediate()) return s;
            answered = true;
            if (s == ResourcePackStatus.ACCEPTED) {
                // 1,8 MB'lik paket (cogu zaman onbellekte) birkac saniyede iner. Inmiyorsa istemcinin paket kuyrugu
                // baska sunucudan kalan buyuk indirmelerle (Strike) tikali: oyuncuyu bekletme, paketi oyunda sor.
                accepted = true;
                deadline = System.currentTimeMillis() + downloadWait * 1000L;
            } else {
                downloaded = true;
                deadline = System.currentTimeMillis() + loadWait * 1000L;
            }
        }
        plugin.getLogger().info(name + " paket cevabi gelmedi (" + (downloaded ? "yukleme" : accepted ? "indirme" : "ilk cevap") + " zaman asimi) " + host(url));
        conn.getAudience().clearResourcePacks();
        return downloaded ? ResourcePackStatus.FAILED_DOWNLOAD : null;
    }

    private static String host(String url) {
        try { return URI.create(url).getHost(); } catch (Exception e) { return "?"; }
    }
}
