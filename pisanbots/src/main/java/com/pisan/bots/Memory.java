package com.pisan.bots;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;

/** Botun kalici hafizasi (bots/<isim>.yml): evi, yaptiklari, yasadiklari, arkadasliklari. Sohbette yalniz buradaki gercekler kullanilir. */
final class Memory {

    /** Yasanmis bir olay: tur, kisi/deger, zaman. */
    record Event(String kind, String what, long at) { }
    /** Bir yapi: tur ve kapladigi alan. */
    record Work(String kind, int x, int y, int z, int w, int d, long seed, String wood, boolean done, long at) { }

    final File file;
    boolean home; int hx, hy, hz;
    final List<Work> works = new ArrayList<>();
    final Deque<Event> events = new ArrayDeque<>();
    final Map<String, Integer> bonds = new HashMap<>();
    final Map<String, Long> stats = new TreeMap<>();
    long played, lastSeen, firstSeen;
    String kingdomName = "";
    boolean chest; int cx, cy, cz;

    Memory(File f) {
        file = f;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        home = y.getBoolean("home.set"); hx = y.getInt("home.x"); hy = y.getInt("home.y"); hz = y.getInt("home.z");
        chest = y.getBoolean("chest.set"); cx = y.getInt("chest.x"); cy = y.getInt("chest.y"); cz = y.getInt("chest.z");
        played = y.getLong("played"); lastSeen = y.getLong("last-seen"); firstSeen = y.getLong("first-seen", System.currentTimeMillis());
        for (String s : y.getStringList("works")) try {
            String[] a = s.split(",");
            works.add(new Work(a[0], i(a[1]), i(a[2]), i(a[3]), i(a[4]), i(a[5]), Long.parseLong(a[6]), a[7], Boolean.parseBoolean(a[8]), Long.parseLong(a[9])));
        } catch (RuntimeException ignored) { }
        for (String s : y.getStringList("events")) { String[] a = s.split("\\|", 3); if (a.length == 3) events.add(new Event(a[0], a[1], Long.parseLong(a[2]))); }
        for (var sec : List.of("bonds", "stats")) if (y.getConfigurationSection(sec) != null) for (String k : y.getConfigurationSection(sec).getKeys(false)) {
            if (sec.equals("bonds")) bonds.put(k, y.getInt(sec + "." + k)); else stats.put(k, y.getLong(sec + "." + k));
        }
    }
    private static int i(String s) { return Integer.parseInt(s); }

    synchronized void event(String kind, String what) { events.addLast(new Event(kind, what == null ? "" : what.replace("|", " "), System.currentTimeMillis())); while (events.size() > 40) events.removeFirst(); }
    synchronized Event last(String kind, long within) {
        Event r = null; long now = System.currentTimeMillis();
        for (Event e : events) if (e.kind.equals(kind) && now - e.at <= within) r = e;
        return r;
    }
    void add(String stat, long n) { stats.merge(stat, n, Long::sum); }
    long stat(String s) { return stats.getOrDefault(s, 0L); }
    void bond(String who, int d) { bonds.merge(who, d, (a, b) -> Math.max(-20, Math.min(30, a + b))); }
    int bond(String who) { return bonds.getOrDefault(who, 0); }

    synchronized String dump() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("home.set", home); y.set("home.x", hx); y.set("home.y", hy); y.set("home.z", hz);
        y.set("chest.set", chest); y.set("chest.x", cx); y.set("chest.y", cy); y.set("chest.z", cz);
        y.set("played", played); y.set("last-seen", lastSeen); y.set("first-seen", firstSeen);
        List<String> l = new ArrayList<>();
        for (Work w : works) l.add(String.join(",", w.kind, "" + w.x, "" + w.y, "" + w.z, "" + w.w, "" + w.d, "" + w.seed, w.wood, "" + w.done, "" + w.at));
        y.set("works", l);
        l = new ArrayList<>();
        for (Event e : events) l.add(e.kind + "|" + e.what + "|" + e.at);
        y.set("events", l);
        for (var e : bonds.entrySet()) y.set("bonds." + e.getKey(), e.getValue());
        for (var e : stats.entrySet()) y.set("stats." + e.getKey(), e.getValue());
        return y.saveToString();
    }

    /** Gecici dosyaya yazip yerine tasir: yarim dosya kalmaz. */
    void save() {
        try {
            file.getParentFile().mkdirs();
            var tmp = new File(file.getPath() + ".tmp").toPath();
            java.nio.file.Files.writeString(tmp, dump());
            java.nio.file.Files.move(tmp, file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException e) { org.bukkit.Bukkit.getLogger().warning("[PisanBots] hafiza kaydedilemedi: " + e.getMessage()); }
    }
}
