package com.pisan.core;

import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;

/** Gunluk giris odulu (/odul): ust uste gunlerde artar, 7. gunde anahtar. Rutbe carpani uygulanir. */
public final class DailyReward implements Listener, CommandExecutor, TabCompleter {

    private final PisanCore plugin;
    private final File file;
    private final Map<UUID, String> last = new HashMap<>();
    private final Map<UUID, Integer> streak = new HashMap<>();

    public DailyReward(PisanCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "daily.yml");
    }

    private String pre() { return PisanCore.color(plugin.getConfig().getString("messages.prefix", "")); }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String u : y.getKeys(false)) {
            last.put(UUID.fromString(u), y.getString(u + ".last", ""));
            streak.put(UUID.fromString(u), y.getInt(u + ".streak"));
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (UUID u : last.keySet()) { y.set(u + ".last", last.get(u)); y.set(u + ".streak", streak.getOrDefault(u, 0)); }
        try { plugin.getDataFolder().mkdirs(); y.save(file); } catch (IOException ex) { plugin.getLogger().severe("daily.yml: " + ex.getMessage()); }
    }

    private boolean canClaim(UUID id) { return !LocalDate.now(Util.TZ).toString().equals(last.get(id)); }

    /** Bugun alinirsa kacinci gun olur (1..7). */
    private int nextDay(UUID id) {
        LocalDate today = LocalDate.now(Util.TZ);
        String l = last.get(id);
        int s = streak.getOrDefault(id, 0);
        if (l != null && l.equals(today.minusDays(1).toString())) return s % 7 + 1;
        return 1;
    }

    private void claim(Player p) {
        UUID id = p.getUniqueId();
        if (!canClaim(id)) { p.sendMessage(pre() + "§7Bugünkü ödülünü aldın. §8Yarın tekrar gel! (seri: " + streak.getOrDefault(id, 0) + ". gün)"); return; }
        int day = nextDay(id);
        List<Double> coins = plugin.getConfig().getDoubleList("daily.coins");
        double base = coins.isEmpty() ? 1000 : coins.get(Math.min(day, coins.size()) - 1);
        double mult = plugin.ranks() == null ? 1 : plugin.ranks().dailyMult(id);
        double c = Math.round(base * mult);
        plugin.store().deposit(id, c);
        String key = plugin.getConfig().getString("daily.day7-key", "madenci");
        boolean gotKey = day == 7 && key != null && !key.isEmpty();
        if (gotKey) plugin.giveKey(id, key, 1);
        last.put(id, LocalDate.now(Util.TZ).toString());
        streak.put(id, day);
        save();
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.5f);
        p.sendMessage(pre() + "§a" + day + ". gün ödülü: §6+" + PisanCore.fmt(c) + " Coin" + (mult > 1 ? " §7(x" + mult + " rütbe)" : "")
                + (gotKey ? " §8+ §e1 anahtar!" : " §8(7. günde anahtar)"));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!canClaim(p.getUniqueId())) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !canClaim(p.getUniqueId())) return;
            p.sendMessage(LegacyComponentSerializer.legacySection()
                    .deserialize(pre() + "§eGünlük ödülün hazır! §a§n[Tıkla]§r §7veya §f/odul §8(" + nextDay(p.getUniqueId()) + ". gün)")
                    .clickEvent(ClickEvent.runCommand("/odul")));
        }, 100L);
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (s instanceof Player p) claim(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) { return List.of(); }
}
