package com.pisan.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/**
 * SMP'ye gelen oyuncuyu sohbetten krallik kurmaya yonlendirir: gunluk odul, ev, para, krallik; sonra ilk toprak ve davet.
 * Adimlar o anki durumdan hesaplanir, ayrica kayit tutulmaz. Ilk ek bolge alininca kendiliginden susar.
 * /rehber listeyi gosterir, /rehber kapat | ac otomatik mesajlari yonetir.
 */
public final class SmpGuide implements Listener, CommandExecutor, TabCompleter {

    private record Step(boolean done, String text, String button, String command, boolean run) { }

    private final PisanCore plugin;
    private final NamespacedKey off;
    private final Map<UUID, Long> shown = new HashMap<>();      // son otomatik mesaj
    private final Set<UUID> rich = new HashSet<>();             // "paran yetti" denildi
    private final Set<UUID> landless = new HashSet<>();         // kralligi yokken gorulenler

    public SmpGuide(PisanCore plugin) { this.plugin = plugin; this.off = new NamespacedKey(plugin, "smp_guide_off"); }

    public void start() { Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 60L); }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }
    private boolean inSmp(Player p) { return InventoryManager.SMP.equals(plugin.separator().group(p)) && InventoryManager.SMP.equals(plugin.store().mode(p.getUniqueId())); }
    private double cost() { return plugin.getConfig().getDouble("kingdoms.create-cost", 5000); }
    private double coins(Player p) { return Math.floor(plugin.store().get(p.getUniqueId(), InventoryManager.SMP)); }

    /** Oyuncuya otomatik yonlendirme gosterilir mi. */
    boolean active(Player p) { return !p.getPersistentDataContainer().has(off, PersistentDataType.BYTE) && steps(p).stream().anyMatch(s -> !s.done); }

    // ======================= adimlar =======================
    private List<Step> steps(Player p) {
        UUID id = p.getUniqueId();
        KingdomManager.Kingdom k = plugin.kingdoms().of(id);
        if (k == null) {
            double c = coins(p), need = cost();
            Collection<?> homes = plugin.homes().all().get(id);
            return List.of(
                    new Step(plugin.daily().claimed(id, InventoryManager.SMP), "Günlük ödülünü al, ilk paran cebine girsin", "/odul", "/odul", true),
                    new Step(homes != null && !homes.isEmpty(), "§e/rtp §file uzaklaş, beğendiğin yerde ev kur", "/sethome", "/sethome", false),
                    new Step(c >= need, "§6" + PisanCore.fmt(need) + " Coin §ftopla §7(" + PisanCore.fmt(Math.min(c, need)) + "/" + PisanCore.fmt(need) + ")", "/gorevler", "/gorevler", true),
                    new Step(false, "Başkentin olacak yerde dur, krallığını kur", "/krallik kur", "/krallik kur ", false));
        }
        if (!k.king.equals(id)) return List.of(); // uyeyi krali yonlendirir
        boolean grown = k.land.size() > 1;
        double claim = plugin.kingdoms().claimCost(k);
        return List.of(
                new Step(grown || k.treasury >= claim, "Hazineye §6" + PisanCore.fmt(claim) + " Coin §fyatır §7(şu an " + PisanCore.fmt(Math.floor(k.treasury)) + ")", "/krallik yatir", "/krallik yatir ", false),
                new Step(grown, "Haritayı aç, başkentine komşu bir bölge al §7(SHIFT + F)", "/harita", "/harita", true),
                new Step(k.members.size() > 1 || grown, "Arkadaşlarını davet et, toprak sınırın büyüsün", "/krallik davet", "/krallik davet ", false));
    }

    private static Component text(String s) { return LegacyComponentSerializer.legacySection().deserialize(s); }

    private static Component button(Step s) {
        return text("§a§l[" + s.button + "]").clickEvent(s.run ? ClickEvent.runCommand(s.command) : ClickEvent.suggestCommand(s.command))
                .hoverEvent(HoverEvent.showText(text(s.run ? "§7Tıkla: §f" + s.command : "§7Tıkla, sohbete yazılsın: §f" + s.command)));
    }

    /** Tum adimlar. */
    private void full(Player p) {
        shown.put(p.getUniqueId(), System.currentTimeMillis());
        List<Step> l = steps(p);
        KingdomManager.Kingdom k = plugin.kingdoms().of(p.getUniqueId());
        if (l.isEmpty()) { p.sendMessage(pre() + "§7" + k.title() + " §7krallığındasın. Menü: §e/krallik §7Harita: §eSHIFT + F"); return; }
        long done = l.stream().filter(s -> s.done).count();
        p.sendMessage("");
        p.sendMessage(k == null ? "§6§l⚔ SMP'ye geldin! §eHedefin: §6" + PisanCore.fmt(cost()) + " Coin §etopla ve krallığını kur. §8(" + done + "/" + l.size() + ")"
                : "§6§l⚑ " + k.title() + " §ekrallığını büyüt! §8(" + done + "/" + l.size() + ")");
        if (plugin.lobbyWorld(p.getWorld())) p.sendMessage(text(" §e▶ §fÖnce SMP dünyasına in: ").append(button(new Step(false, "", "/smp", "/smp", true))));
        int n = 1;
        boolean next = true;
        for (Step s : l) {
            Component c = text(s.done ? " §a✔ §8" + n + ". §7" + org.bukkit.ChatColor.stripColor(s.text) : (next ? " §e▶ " : " §8• ") + "§7" + n + ". §f" + s.text + " ");
            p.sendMessage(s.done ? c : c.append(button(s)));
            if (!s.done) next = false;
            if (k == null && n == 3 && !s.done) p.sendMessage("     §7Para için: görev yap, maden kaz, canavar öldür; topladığını §e/sat §7ile sat.");
            n++;
        }
        if (k == null) p.sendMessage(" §8Davet edildiysen: §7/krallik kabul §8• Mesajları kapat: §7/rehber kapat");
        p.sendMessage("");
    }

    /** Sadece siradaki adim, tek satir. */
    void next(Player p) {
        for (Step s : steps(p)) if (!s.done) {
            shown.put(p.getUniqueId(), System.currentTimeMillis());
            p.sendMessage(text(pre() + "§eSıradaki adım: §f" + s.text + " ").append(button(s)).append(text(" §8(/rehber)")));
            return;
        }
    }

    // ======================= otomatik mesajlar =======================
    /** SMP'ye giriste ve Skyblock'tan geciste. */
    void entered(Player p) {
        Long last = shown.get(p.getUniqueId());
        if (last != null && System.currentTimeMillis() - last < 60_000) return; // giris + mod degisimi ust uste gelmesin
        if (inSmp(p) && active(p)) full(p);
    }

    private void tick() {
        long now = System.currentTimeMillis(), every = (long) (plugin.getConfig().getDouble("guide.remind-minutes", 10) * 60_000);
        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            if (!inSmp(p) || p.isDead() || !shown.containsKey(id)) continue; // once giris mesaji
            KingdomManager.Kingdom k = plugin.kingdoms().of(id);
            if (k == null) landless.add(id);
            else if (landless.remove(id) && active(p)) { full(p); continue; }  // kralligini yeni kurdu
            if (!active(p) || plugin.combat().inCombat(p)) continue;
            if (k == null && coins(p) < cost()) rich.remove(id);
            else if (k == null && rich.add(id)) {
                shown.put(id, now);
                p.sendTitle("§6§lParan yetti!", "§eArtık krallığını kurabilirsin", 10, 60, 20);
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1f);
                Step s = steps(p).get(3);
                p.sendMessage(text(pre() + "§a" + PisanCore.fmt(cost()) + " Coin topladın! §fBaşkentin olacak yere git ve krallığını kur: ").append(button(s))
                        .append(text(" §7<isim> <etiket> §8(ör: /krallik kur Osmanli OSM)")));
                continue;
            }
            if (every > 0 && now - shown.get(id) >= every) next(p);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { UUID id = e.getPlayer().getUniqueId(); shown.remove(id); rich.remove(id); landless.remove(id); }

    // ======================= komut =======================
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Sadece oyuncular."); return true; }
        if (a.length > 0 && a[0].equalsIgnoreCase("kapat")) {
            p.getPersistentDataContainer().set(off, PersistentDataType.BYTE, (byte) 1);
            p.sendMessage(pre() + "§7Yönlendirme mesajları kapatıldı. §8Açmak için: /rehber ac");
            return true;
        }
        if (a.length > 0 && (a[0].equalsIgnoreCase("ac") || a[0].equalsIgnoreCase("aç"))) {
            p.getPersistentDataContainer().remove(off);
            p.sendMessage(pre() + "§aYönlendirme mesajları açıldı.");
        }
        if (inSmp(p)) full(p); else p.sendMessage(pre() + "§7Bu rehber SMP içindir. §e/smp");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        return a.length != 1 ? List.of() : List.of("ac", "kapat").stream().filter(x -> x.startsWith(a[0].toLowerCase(Locale.ROOT))).toList();
    }
}
