package com.pisan.core;

import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Sound;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;

/**
 * Gunluk giris odulu (/odul): ust uste gunlerde artar, 7. gunde anahtar. Rutbe carpani uygulanir.
 * Skyblock ve SMP serileri ayridir. daily.yml: <uuid>.last/.streak = Skyblock, <uuid>.smp.last/.streak = SMP.
 */
public final class DailyReward implements CommandExecutor, TabCompleter {

    private final PisanCore plugin;
    private final File file;
    private final Map<String, String> last = new HashMap<>();    // yaml yolu -> son gun
    private final Map<String, Integer> streak = new HashMap<>();
    private final Set<String> reminded = new HashSet<>();

    public DailyReward(PisanCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "daily.yml");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String u : y.getKeys(false)) {
            for (String k : List.of(u, u + ".smp")) if (y.isSet(k + ".last")) {
                last.put(k, y.getString(k + ".last", ""));
                streak.put(k, y.getInt(k + ".streak"));
            }
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (String u : last.keySet()) { y.set(u + ".last", last.get(u)); y.set(u + ".streak", streak.getOrDefault(u, 0)); }
        try { plugin.getDataFolder().mkdirs(); Util.save(y, file); } catch (IOException ex) { plugin.getLogger().severe("daily.yml: " + ex.getMessage()); }
    }

    /** Oyuncunun su anki moduna ait kayit yolu. */
    private String path(UUID id) { return InventoryManager.SMP.equals(plugin.store().mode(id)) ? id + ".smp" : id.toString(); }

    private boolean canClaim(String id) { return !LocalDate.now(Util.TZ).toString().equals(last.get(id)); }

    /** Bugunku odul o modda alindi mi. */
    boolean claimed(UUID id, String mode) { return !canClaim(InventoryManager.SMP.equals(mode) ? id + ".smp" : id.toString()); }

    /** Bugun alinirsa kacinci gun olur (1..7). */
    private int nextDay(String id) {
        LocalDate today = LocalDate.now(Util.TZ);
        String l = last.get(id);
        int s = streak.getOrDefault(id, 0);
        if (l != null && l.equals(today.minusDays(1).toString())) return s % 7 + 1;
        return 1;
    }

    private void claim(Player p) {
        UUID id = p.getUniqueId();
        String path = path(id), mode = InventoryManager.modeName(plugin.store().mode(id));
        if (!canClaim(path)) { p.sendMessage(pre() + "§7Bugünkü " + mode + " ödülünü aldın. §8Yarın tekrar gel! (seri: " + streak.getOrDefault(path, 0) + ". gün)"); return; }
        int day = nextDay(path);
        List<Double> coins = plugin.getConfig().getDoubleList("daily.coins");
        double base = coins.isEmpty() ? 1000 : coins.get(Math.min(day, coins.size()) - 1);
        double mult = plugin.ranks() == null ? 1 : plugin.ranks().dailyMult(id);
        double c = Math.round(base * mult);
        plugin.store().deposit(id, c);
        String key = plugin.getConfig().getString("daily.day7-key", "madenci");
        boolean gotKey = day == 7 && key != null && !key.isEmpty();
        if (gotKey) plugin.giveKey(id, key, 1);
        last.put(path, LocalDate.now(Util.TZ).toString());
        streak.put(path, day);
        save();
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.5f);
        p.sendMessage(pre() + "§a" + mode + " " + day + ". gün ödülü: §6+" + PisanCore.fmt(c) + " Coin" + (mult > 1 ? " §7(x" + mult + " rütbe)" : "")
                + (gotKey ? " §8+ §e1 anahtar!" : " §8(7. günde anahtar)"));
    }

    /** Bulundugu modun odulu alinmadiysa hatirlatir (mod basina gunde bir kez). */
    void remind(Player p) {
        String path = path(p.getUniqueId());
        if (!canClaim(path) || !reminded.add(path + LocalDate.now(Util.TZ))) return;
        p.sendMessage(LegacyComponentSerializer.legacySection()
                .deserialize(pre() + "§e" + InventoryManager.modeName(plugin.store().mode(p.getUniqueId())) + " günlük ödülün hazır! §a§n[Tıkla]§r §7veya §f/odul §8(" + nextDay(path) + ". gün)")
                .clickEvent(ClickEvent.runCommand("/odul")));
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (s instanceof Player p) claim(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) { return List.of(); }
}
