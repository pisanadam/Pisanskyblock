package com.pisan.games;

import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent;
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Girisleri sunucu yeniden acilsa da silinmeyen bir dosyaya yazar (plugins/PisanGames/baglanti.log):
 * exaroton sadece son acilisin konsolunu sakliyor, takilan girisler kayboluyordu.
 */
public final class ConnLog implements Listener {
    private static final DateTimeFormatter F = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");
    private static final long MAX = 2_000_000;
    private static File file;

    public ConnLog(PisanGames plugin) {
        file = new File(plugin.getDataFolder(), "baglanti.log");
        write("---- sunucu acildi (" + plugin.getPluginMeta().getVersion() + ")");
    }

    public static synchronized void write(String line) {
        if (file == null) return;
        try {
            if (file.length() > MAX) {
                File old = new File(file.getParentFile(), "baglanti.old.log");
                old.delete();
                file.renameTo(old);
            }
            try (FileWriter w = new FileWriter(file, true)) { w.write(LocalDateTime.now().format(F) + " " + line + "\n"); }
        } catch (IOException ignored) {}
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void preLogin(AsyncPlayerPreLoginEvent e) {
        write("giris " + e.getName() + " " + e.getAddress().getHostAddress() + " host=" + e.getHostname()
                + (e.isTransferred() ? " (transfer)" : "") + " -> " + e.getLoginResult());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void configure(AsyncPlayerConnectionConfigureEvent e) {
        write("yapilandirma " + e.getConnection().getProfile().getName() + " protokol " + Auth.protocol(e.getConnection().getProfile().getId()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void join(PlayerJoinEvent e) { write("oyunda " + e.getPlayer().getName() + " istemci " + e.getPlayer().getClientBrandName()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void kick(PlayerKickEvent e) {
        write("atildi " + e.getPlayer().getName() + ": " + net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(e.reason()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void quit(PlayerQuitEvent e) { write("cikti " + e.getPlayer().getName() + " " + e.getReason()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void close(PlayerConnectionCloseEvent e) { write("baglanti kapandi " + e.getPlayerName() + " " + e.getIpAddress().getHostAddress()); }
}
