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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Zorunlu lobi kaynak paketi (3D portallar, 3D yazilar, blok dokulari). Giris penceresinden sonra,
 * oyuncu daha dunyaya girmeden (yapilandirma asamasinda) gonderilir ve yuklenmesi beklenir; reddeden
 * ya da indiremeyen oyuncu lobiye alinmaz. 1.21.4'ten eski istemciler 3D modelleri gosteremedigi icin
 * onlara gonderilmez (lobi onlara duz yazilarla gorunur).
 */
public final class LobbyPack implements Listener {
    private final PisanGames plugin;

    public LobbyPack(PisanGames plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGH)
    public void onConfigure(AsyncPlayerConnectionConfigureEvent e) {
        PlayerConfigurationConnection conn = e.getConnection();
        UUID id = conn.getProfile().getId();
        String name = conn.getProfile().getName();
        if (id == null || name == null || !conn.isConnected() || name.equals(plugin.probeName())) return;
        String url = plugin.getConfig().getString("resource-pack.url", "");
        String sha1 = plugin.getConfig().getString("resource-pack.sha1", "");
        if (url.isBlank() || Auth.protocol(id) < LobbyDecor.MODEL_PROTOCOL) return;
        boolean required = plugin.getConfig().getBoolean("resource-pack.required", true);

        CompletableFuture<ResourcePackStatus> done = new CompletableFuture<>();
        ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(
                UUID.nameUUIDFromBytes(("pisangames-lobby-" + sha1).getBytes()), URI.create(url), sha1);
        conn.getAudience().sendResourcePacks(ResourcePackRequest.resourcePackRequest()
                .packs(info)
                .required(required)
                .replace(true)
                .prompt(Component.text("PISAN GAMES", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD)
                        .append(Component.text(" 3D lobi paketi gerekli (portallar, 3D yazılar, bloklar).", NamedTextColor.WHITE)))
                .callback((uuid, status, audience) -> { if (!status.intermediate()) done.complete(status); }));
        ResourcePackStatus st;
        try { st = done.get(90, TimeUnit.SECONDS); }
        catch (Exception ex) { st = ResourcePackStatus.FAILED_DOWNLOAD; }
        if (st == ResourcePackStatus.SUCCESSFULLY_LOADED || !required) return;
        plugin.getLogger().info(name + " lobi paketini yuklemedi: " + st);
        if (conn.isConnected())
            conn.disconnect(Component.text("Pisan Games lobisi 3D kaynak paketi ister.\n\n", NamedTextColor.RED)
                    .append(Component.text(st == ResourcePackStatus.DECLINED
                            ? "Sunucu listesinde Pisan Games → Düzenle → Kaynak Paketleri: Açık yap, sonra tekrar gir."
                            : "Paket indirilemedi, birazdan tekrar dene.", NamedTextColor.WHITE)));
    }
}
