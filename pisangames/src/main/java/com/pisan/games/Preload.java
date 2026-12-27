package com.pisan.games;

import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Diger sunucularin (Strike, Arcade) paketlerini oyuncu lobideyken onceden indirtir. Minecraft indirdigi paketi
 * paket kimligi + SHA1 ile onbellege koyar; hedef sunucu ayni kimlik ve SHA1 ile paketi gonderince
 * istemci dosyayi tekrar indirmez. Lobide uygulanmasinlar diye her parca indirilir indirilmez kaldirilir.
 *
 * config: preload.<ad>.id-prefix ("pisanstrike:"), .cdn-url (yedek adres), .files ("dosya sha1" listesi).
 * Dosyalar plugins/PisanGames/packs/ icindeyse once oyun portundan (PackHttp) sunulur.
 */
public final class Preload implements Listener {
    private record Part(UUID id, String file, String sha1, String cdnUrl) {}

    private final PisanGames plugin;
    private final List<Part> parts = new ArrayList<>();
    private final Map<UUID, Set<UUID>> pending = new ConcurrentHashMap<>();
    /** Paketleri bir kez indirmis oyuncular (uuid -> parca listesinin imzasi). Istemci her uygulamada
     *  tum Strike dokularini yeniden yukledigi icin on indirme oyuncu basina sadece bir kez yapilir. */
    private final java.io.File doneFile;
    private final org.bukkit.configuration.file.YamlConfiguration done;
    private String signature = "";
    /** Oyuncu -> bu ana kadar baska sunucuya gonderilmemeli (ms). Asagidaki busy() aciklamasina bak. */
    private final Map<UUID, Long> until = new ConcurrentHashMap<>();
    private static final long MAX_WAIT = 90_000L, NO_SIGNAL = 30_000L, SETTLE = 7_000L;

    /**
     * Istemci paketleri indiriyor ya da kaldirilinca dokularini yeniliyor mu? Bu sirada transfer edilen istemci
     * "Mojang" yukleme ekraninda kilitlenir (doku yenilemesi yarida kalir), o yuzden gecis biraz bekletilir.
     * Istemci her yenileme bitince lobi paketini yeniden "yuklendi" diye bildirir: son bildirimden SETTLE kadar sonra serbest.
     */
    public boolean busy(UUID u) {
        Long t = until.get(u);
        if (t == null) return false;
        if (System.currentTimeMillis() < t) return true;
        until.remove(u);
        return false;
    }

    public Preload(PisanGames plugin) {
        this.plugin = plugin;
        doneFile = new java.io.File(plugin.getDataFolder(), "preload-done.yml");
        done = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(doneFile);
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("preload");
        if (sec == null) return;
        for (String k : sec.getKeys(false)) {
            String prefix = sec.getString(k + ".id-prefix", "");
            String cdn = sec.getString(k + ".cdn-url", "");
            for (String line : sec.getStringList(k + ".files")) {
                String[] f = line.trim().split("\\s+");
                if (f.length < 2) continue;
                parts.add(new Part(UUID.nameUUIDFromBytes((prefix + f[0]).getBytes(StandardCharsets.UTF_8)), f[0], f[1], cdn + f[0]));
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Part pt : parts) sb.append(pt.sha1());
        signature = Integer.toHexString(sb.toString().hashCode());
        if (!parts.isEmpty()) plugin.getLogger().info("Onceden indirilecek paket parcasi: " + parts.size());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (parts.isEmpty() || LobbyDecor.webClient(p) || Auth.protocol(p.getUniqueId()) < LobbyDecor.MODEL_PROTOCOL) return;
        if (signature.equals(done.getString(p.getUniqueId().toString()))) return;
        // lobi paketi otursun, sonra (ayni anda bir istek) arka planda indir
        Bukkit.getScheduler().runTaskLater(plugin, () -> send(p), 100L);
    }

    private void send(Player p) {
        // marka girişte henuz gelmemis olabilir: web/APK istemcisi ya da bilinmeyen istemciye gonderme
        if (!p.isOnline() || p.getClientBrandName() == null || LobbyDecor.webClient(p)) return;
        String self = plugin.selfPackUrl();
        String base = self.isBlank() ? "" : self.substring(0, self.lastIndexOf('/') + 1);
        List<ResourcePackInfo> infos = new ArrayList<>();
        Set<UUID> ids = ConcurrentHashMap.newKeySet();
        for (Part pt : parts) {
            boolean local = !base.isBlank() && new java.io.File(plugin.getDataFolder(), "packs/" + pt.file()).isFile();
            infos.add(ResourcePackInfo.resourcePackInfo(pt.id(), URI.create(local ? base + pt.file() : pt.cdnUrl()), pt.sha1()));
            ids.add(pt.id());
        }
        pending.put(p.getUniqueId(), ids);
        p.sendResourcePacks(ResourcePackRequest.resourcePackRequest().packs(infos).required(false).replace(false)
                .prompt(Component.text("Strike ve Arcade paketleri şimdiden indirilsin mi? (oyunlara girince beklemezsin)", NamedTextColor.YELLOW)));
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent e) {
        Set<UUID> ids = pending.get(e.getPlayer().getUniqueId());
        if (ids == null && e.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED)
            until.computeIfPresent(e.getPlayer().getUniqueId(), (k, v) -> System.currentTimeMillis() + SETTLE);
        if (ids == null || !ids.contains(e.getID())) return;
        var st = e.getStatus();
        if (st == PlayerResourcePackStatusEvent.Status.ACCEPTED) {
            until.putIfAbsent(e.getPlayer().getUniqueId(), System.currentTimeMillis() + MAX_WAIT);
            return;
        }
        // indirildi (onbellekte) ya da hata: lobide uygulanmasin
        ids.remove(e.getID());
        e.getPlayer().removeResourcePacks(e.getID());
        if (st != PlayerResourcePackStatusEvent.Status.DOWNLOADED)
            plugin.getLogger().info(e.getPlayer().getName() + " on indirme " + st + " " + e.getID());
        if (ids.isEmpty()) {
            until.computeIfPresent(e.getPlayer().getUniqueId(), (k, v) -> System.currentTimeMillis() + (LobbyPack.NO_PACK.contains(k) ? NO_SIGNAL : MAX_WAIT));
            pending.remove(e.getPlayer().getUniqueId());
            done.set(e.getPlayer().getUniqueId().toString(), signature);
            try { done.save(doneFile); } catch (java.io.IOException ex) { plugin.getLogger().warning("preload-done.yml yazilamadi: " + ex); }
            plugin.getLogger().info(e.getPlayer().getName() + " diger sunucularin paketlerini onceden indirdi");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { pending.remove(e.getPlayer().getUniqueId()); until.remove(e.getPlayer().getUniqueId()); }
}
