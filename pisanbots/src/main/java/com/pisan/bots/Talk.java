package com.pisan.bots;

import net.minecraft.world.entity.LivingEntity;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sohbet. Butun cumleler kaliplar.txt ve kisiler.txt icinden gelir; {..} yerlerine botun hafizasindaki ve oyundaki gercekler konur,
 * gercek yoksa o cumle hic soylenmez. Boylece kimse yasamadigi seyi anlatmaz.
 */
final class Talk {

    private record Topic(String id, Pattern sign) { }
    private record Say(long tick, UUID who, String text, String to) { }
    private static final Pattern FACT = Pattern.compile("\\{(\\w+)}");
    private static final Locale TR = Locale.forLanguageTag("tr");

    private final PisanBots pl;
    private final Map<String, List<String>> lines = new HashMap<>();
    private final List<Topic> topics = new ArrayList<>();
    private final Map<String, Map<String, List<String>>> own = new HashMap<>();
    private final Deque<String> used = new ArrayDeque<>();
    private final PriorityQueue<Say> queue = new PriorityQueue<>(Comparator.comparingLong(Say::tick));
    private final Map<UUID, Long> busy = new HashMap<>();          // botun yazmayi bitirecegi tik
    private final Map<UUID, UUID> partner = new HashMap<>();        // gercek oyuncu -> en son konustugu bot
    private final Map<UUID, Long> partnerAt = new HashMap<>();
    private final Map<UUID, String> lastTopic = new HashMap<>();
    private final Map<String, Long> momentAt = new HashMap<>();
    private final Random rnd = new Random();
    private long tick, nextIdle = 1200; private String fix;

    Talk(PisanBots p) {
        pl = p;
        try (BufferedReader r = p.read("kaliplar.txt")) {
            String key = null;
            for (String l; (l = r.readLine()) != null; ) {
                l = l.strip(); if (l.isEmpty() || l.startsWith("#")) continue;
                if (l.startsWith("[")) {
                    int e = l.indexOf(']'); key = l.substring(1, e); String rx = l.substring(e + 1).strip();
                    lines.computeIfAbsent(key, k -> new ArrayList<>());
                    if (key.startsWith("konu.") && !rx.isEmpty()) topics.add(new Topic(key, Pattern.compile(rx)));
                } else if (key.equals("sohbet")) lines.get(key).add(l);
                else for (String x : l.split(";")) if (!x.isBlank()) lines.get(key).add(x.strip());
            }
        } catch (IOException | RuntimeException e) { p.getLogger().severe("kaliplar.txt: " + e); }
        try (BufferedReader r = p.read("kisiler.txt")) {
            for (String l; (l = r.readLine()) != null; ) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] a = l.split("\\|"); Map<String, List<String>> m = new HashMap<>();
                for (int i = 1; i < a.length && i < 4; i++) m.put(i == 1 ? "selam" : i == 2 ? "veda" : "dusunce", Arrays.stream(a[i].split(";")).map(String::strip).filter(x -> !x.isEmpty()).toList());
                own.put(a[0].strip(), m);
            }
        } catch (IOException | RuntimeException e) { p.getLogger().severe("kisiler.txt: " + e); }
    }
    int size() { int n = 0; for (var l : lines.values()) n += l.size(); for (var m : own.values()) for (var l : m.values()) n += l.size(); return n; }

    // ======================= gercekler =======================
    private static final Map<String, String[]> WORK = new HashMap<>();
    static {
        for (String s : ("ev:ev:evi/kule:kule:kuleyi/ciftlik:tarla:tarlayı/kuyu:kuyu:kuyuyu/heykel:heykel:heykeli/bahce:bahçe:bahçeyi/agil:ağıl:ağılı/pazar:pazar yeri:pazar yerini/sera:sera:serayı/fener:deniz feneri:deniz fenerini/degirmen:değirmen:değirmeni "
                + "/piramit:piramit:piramidi/agacev:ağaç ev:ağaç evi/kubbe:kubbe:kubbeyi/kamelya:kamelya:kamelyayı/kampalani:kamp alanı:kamp alanını/kapi:giriş kapısı:giriş kapısını/sur:sur:surları/kale:kale:kaleyi/gemi:gemi:gemiyi/anit:anıt:anıtı "
                + "/lamba:lambalı yol:lambalı yolu/arma:arma:armayı/ambar:ambar:ambarı/cesme:çeşme:çeşmeyi").split("/")) { String[] a = s.split(":"); WORK.put(a[0], new String[]{a[1], a[2]}); }
    }
    private static String nom(String k) { String[] a = WORK.get(k); return a == null ? k : a[0]; }
    private static String acc(String k) { String[] a = WORK.get(k); return a == null ? k : a[1]; }

    String mob(LivingEntity e) {
        return switch (e.getBukkitEntity().getType().name()) { case "ZOMBIE", "HUSK", "DROWNED", "ZOMBIE_VILLAGER" -> "zombi"; case "SKELETON", "STRAY", "BOGGED" -> "iskelet"; case "CREEPER" -> "creeper"; case "SPIDER", "CAVE_SPIDER" -> "örümcek"; case "ENDERMAN" -> "enderman"; case "WITCH" -> "cadı"; case "PILLAGER", "VINDICATOR" -> "yağmacı"; case "PHANTOM" -> "phantom"; case "SLIME" -> "slime"; default -> ""; };
    }

    /** Bu botun su an gercekten bildikleri. */
    private Map<String, String> facts(Bot b, String partner) {
        Map<String, String> f = new HashMap<>(); Memory m = b.mem; long h = 3_600_000L, day = 24 * h;
        if (partner != null) f.put("isim", shortName(partner));
        Memory.Event e;
        if ((e = m.last("yapti", 3 * day)) != null) { f.put("yapi", nom(e.what())); f.put("yapiyi", acc(e.what())); }
        for (Memory.Work w : m.works) if (!w.done()) { f.put("suanyapi", nom(w.kind())); f.put("suanyapiyi", acc(w.kind())); }
        int done = 0; for (Memory.Work w : m.works) if (w.done()) done++; if (done > 1) f.put("yapisayi", "" + done);
        if ((e = m.last("maden", 6 * h)) != null) f.put("maden", e.what());
        if ((e = m.last("satti", 3 * h)) != null) f.put("satis", e.what());
        if ((e = m.last("oldu", 2 * h)) != null && !e.what().isEmpty()) f.put("katil", e.what());
        if ((e = m.last("oldurdu", 6 * h)) != null) f.put("kurban", e.what());
        if ((e = m.last("gezdi", 6 * h)) != null) f.put("gezilen", e.what());
        if ((e = m.last("uzak", 6 * h)) != null) f.put("uzak", e.what());
        if ((e = m.last("aksesuar", 2 * day)) != null) f.put("aksesuar", e.what());
        if ((e = m.last("evcil", 2 * day)) != null) f.put("evcil", e.what());
        if ((e = m.last("pazar", 12 * h)) != null) f.put("pazar", e.what());
        if ((e = m.last("ahaldi", 6 * h)) != null) f.put("ahaldi", e.what());
        if ((e = m.last("kasa", 3 * h)) != null) f.put("kasa", e.what());
        if ((e = m.last("elmasset", day)) != null) f.put("elmasset", e.what());
        if (b.hands.rented()) f.put("pisankazma", "");
        if ((e = m.last("balik", 6 * h)) != null) f.put("balik", e.what());
        if ((e = m.last("hasat", 6 * h)) != null) f.put("hasat", e.what());
        if ((e = m.last("av", 6 * h)) != null) f.put("av", e.what());
        if ((e = m.last("gorev", 6 * h)) != null) f.put("gorev", e.what());
        if ((e = m.last("ziyaret", day)) != null) f.put("ziyaret", shortName(e.what()));
        if (m.stat("elmas") > 1) f.put("elmas", "" + m.stat("elmas"));
        if (m.stat("olum") > 1) f.put("olum", "" + m.stat("olum"));
        f.put("coin", "" + (int) pl.realm.coins(b.who.id));
        Realm.K k = pl.realm.of(b.who.id);
        if (k != null) {
            f.put("krallik", k.name()); f.put("uye", "" + k.members().size()); f.put("toprak", "" + k.land().size()); f.put("hazine", "" + (int) k.treasury());
            if (k.king().equals(b.who.id)) f.put("kralim", k.name()); else { Persona p = pl.persona(k.king()); if (p != null) f.put("kral", shortName(p.name)); f.put("uyeyim", k.name()); }
            Realm.W w = pl.realm.war(k); if (w != null) f.put("dusman", w.att().name().equals(k.name()) ? w.def().name() : w.att().name());
        } else f.put("kralsiz", "");
        List<Realm.Quest> q = pl.realm.quests(b.who.id); if (!q.isEmpty()) f.put("gorevim", quest(q.get(rnd.nextInt(q.size())).kind()));
        var w = b.player().getWorld(); if (w.hasStorm()) f.put("yagmur", ""); if (b.life.night()) f.put("gece", ""); else f.put("gunduz", "");
        f.put("is", job(b)); f.put("y", "" + b.body.getBlockY());
        if (b.body.getBlockY() < 40) f.put("yeralti", "");
        if (b.hands.count(org.bukkit.Material.COBBLESTONE) > 80) f.put("tasvar", ""); if (b.hands.free() < 5) f.put("dolu", ""); if (b.hands.count(org.bukkit.Material.TORCH) == 0) f.put("mesalesiz", ""); if (b.hands.count(org.bukkit.Material.BREAD) > 1) f.put("ekmekvar", "");
        if (b.life.armoured()) f.put("zirhli", ""); else f.put("zirhsiz", ""); if (m.last("oldu", 12 * h) == null) f.put("olmedim", "");
        List<String> on = new ArrayList<>(); for (Bot o : pl.bots()) if (o != b && !o.name().equals(partner)) on.add(shortName(o.name())); if (!on.isEmpty()) f.put("biri", on.get(rnd.nextInt(on.size())));
        int bond = -99; String best = null; for (var x : m.bonds.entrySet()) if (x.getValue() > bond) { bond = x.getValue(); best = x.getKey(); } if (bond > 4) f.put("dost", shortName(best));
        return f;
    }
    static String item(int n, org.bukkit.Material m) {
        String s = m.name(); String a = switch (s) { case "DIAMOND" -> "elmas"; case "IRON_INGOT", "RAW_IRON" -> "demir"; case "GOLD_INGOT", "RAW_GOLD" -> "altın"; case "COPPER_INGOT", "RAW_COPPER" -> "bakır"; case "EMERALD" -> "zümrüt"; case "LAPIS_LAZULI" -> "lapis"; case "REDSTONE" -> "kızıltaş"; case "COAL" -> "kömür"; case "COBBLESTONE", "STONE", "COBBLED_DEEPSLATE" -> "taş"; case "WHEAT" -> "buğday"; case "CARROT" -> "havuç"; case "POTATO" -> "patates"; case "STRING" -> "ip"; case "BONE" -> "kemik"; case "GUNPOWDER" -> "barut"; case "LEATHER" -> "deri"; case "OBSIDIAN" -> "obsidyen"; default -> s.endsWith("_LOG") ? "odun" : s.endsWith("_WOOL") ? "yün" : null; };
        return a == null ? "birkaç eşya" : n + " " + a;
    }
    private static String quest(String kind) { return switch (kind) { case "KAZ" -> "blok kazma"; case "CEVHER" -> "cevher"; case "ODUN" -> "odun"; case "OLDUR" -> "yaratık kesme"; case "HASAT" -> "hasat"; case "BALIK" -> "balık"; default -> "günlük"; }; }
    private String job(Bot b) {
        String d = b.doing == null ? "" : b.doing; int i = d.indexOf(':');
        if (i > 0) return acc(d.substring(i + 1)) + " yapıyorum";
        return switch (d) { case "maden" -> "madendeyim"; case "odun" -> "ağaç kesiyorum"; case "insaat" -> "inşaata bakıyorum"; case "tarla" -> "tarladayım"; case "balik" -> "balık tutuyorum"; case "av" -> "yaratık kesiyorum"; case "gezi" -> "etrafı geziyorum"; case "ziyaret" -> "misafirlikteyim"; case "krallik" -> "krallık işlerine bakıyorum"; case "savas" -> "savaştayız"; case "uyku" -> "yatağa gidiyorum"; case "alet" -> "alet yapıyorum"; case "yurt" -> "ev yeri arıyorum"; case "yemek" -> "yemek arıyorum"; default -> "takılıyorum"; };
    }
    /** Insanlar "xBurak_07" yazmaz, "burak" yazar. */
    static String shortName(String n) {
        String s = n.replaceAll("^x(?=[A-Z])", "").replaceAll("(_?TR|_GK|_tr|_x|_ecee|_PvP|_gezer|_kedi|_teyze)$", "").replaceAll("[\\d_]+", " ").strip().split(" ")[0];
        s = s.replaceAll("(?<=[a-zçğıöşü])(?=[A-Z]).*", ""); s = s.replaceAll("(.)\\1{2,}", "$1");
        return (s.length() < 3 ? n : s).toLowerCase(TR);
    }

    // ======================= cumle secimi ve ses =======================
    private String fill(String l, Map<String, String> f) {
        Matcher m = FACT.matcher(l); StringBuilder t = new StringBuilder();
        while (m.find()) { String v = f.get(m.group(1)); if (v == null) return null; m.appendReplacement(t, Matcher.quoteReplacement(v)); }
        return m.appendTail(t).toString().strip().replaceAll(" {2,}", " ");
    }
    private String pick(String key, Bot b, Map<String, String> f) {
        List<String> l = new ArrayList<>(lines.getOrDefault(key, List.of())), mine = own.getOrDefault(b.who.name, Map.of()).getOrDefault(key, List.of());
        if (!mine.isEmpty() && (l.isEmpty() || rnd.nextInt(10) < 5)) l = new ArrayList<>(mine);
        Collections.shuffle(l, rnd); String old = null; int oldAt = 1 << 30; List<String> u = new ArrayList<>(used);
        for (String x : l) { String t = fill(x, f); if (t == null || t.isEmpty()) continue; int i = u.lastIndexOf(x); if (i < 0) { remember(x); return t; } if (i < oldAt) { oldAt = i; old = t; } }
        return old;
    }
    private void remember(String x) { used.addLast(x); while (used.size() > 420) used.removeFirst(); }

    private static final String[][] SHORT = {{"selam", "slm"}, {"tamam", "tmm"}, {"naber", "nbr"}, {"arkadaşlar", "arklar"}, {"bir", "bi"}, {"teşekkürler", "tşk"}, {"eyvallah", "eyw"}, {"inşallah", "inş"}, {"kendine iyi bak", "kib"}, {"görüşürüz", "grşrz"}, {"bir şey", "bişi"}, {"şimdi", "şmdi"}, {"yok", "yk"}};
    private static final String[][] LAZ = {{"yorum", "yrum"}, {"geldim", "geldum"}, {"yaptım", "yaptum"}, {"oldu", "oldi"}, {"aldım", "aldum"}, {"buldum", "buldum da"}, {"değil", "değul"}, {"benim", "benum"}, {"bizim", "bizum"}, {"ne yapıyorsun", "ne yapaysun"}, {"geliyor", "geliy"}, {"var mı", "var midur"}, {"güzel", "cüzel"}};
    private static final String[] LAUGH = {" xd", " :D", " haha", " ahahah", " :)", " ksksk"};
    /** Ayni cumleyi herkes baska yazar. */
    String voice(Persona p, String s) {
        String st = p.style;
        if (!p.calls.isEmpty() && s.length() > 9 && s.length() < 46 && s.contains(" ") && !s.endsWith("?") && rnd.nextInt(6) == 0) { String c = p.calls.get(rnd.nextInt(p.calls.size())); if (!s.contains(c)) s += " " + c; }
        if (st.contains("s")) for (String[] r : SHORT) if (rnd.nextInt(3) == 0) s = s.replaceAll("(?<![\\p{L}])" + r[0] + "(?![\\p{L}])", r[1]);
        if (st.contains("l")) for (String[] r : LAZ) if (rnd.nextInt(4) > 0) s = s.replace(r[0], r[1]);
        if (st.contains("l") && rnd.nextInt(4) == 0) s = (rnd.nextBoolean() ? "ula " : "uy ") + s;
        if (st.contains("u") && rnd.nextInt(3) == 0) s = s.replaceAll("([aeıioöuü])(\\W*)$", "$1$1$1$2");
        if (st.contains("y") && s.length() > 12 && rnd.nextInt(4) == 0) { int i = 2 + rnd.nextInt(s.length() - 5); if (Character.isLetter(s.charAt(i)) && Character.isLetter(s.charAt(i + 1)) && s.charAt(i) != s.charAt(i + 1)) { int w0 = s.lastIndexOf(' ', i) + 1, w1 = s.indexOf(' ', i); fix = s.substring(w0, w1 < 0 ? s.length() : w1).replaceAll("\\W+$", ""); s = s.substring(0, i) + s.charAt(i + 1) + s.charAt(i) + s.substring(i + 2); } }
        if (st.contains("n") || st.contains("r")) { s = s.substring(0, 1).toUpperCase(TR) + s.substring(1); if (!s.matches(".*[.!?:)]$") && !s.startsWith("/")) s += st.contains("r") || rnd.nextInt(3) == 0 ? "." : ""; }
        else if (st.contains("d")) { if (!s.matches(".*[.!?]$")) s += rnd.nextInt(3) == 0 ? ".." : ""; }
        else if (st.contains("k") && rnd.nextInt(4) > 0) s = s.replaceAll("[,.]$", "").replace(",", "");
        if (st.contains("x") && rnd.nextInt(4) == 0 && !s.contains("?")) s += LAUGH[rnd.nextInt(LAUGH.length)];
        if (st.contains("B") && !s.contains("/")) s = s.toUpperCase(TR);
        return s;
    }

    /** Bota soyletir: dusunme + yazma suresi kadar sonra. */
    private long say(Bot b, String s, int think, String to) {
        if (s == null || s.isBlank()) return tick;
        fix = null; String t = voice(b.who, s), word = fix; double speed = 1.5 + (b.who.name.hashCode() & 3) * 0.35;
        long at = Math.max(tick, busy.getOrDefault(b.who.id, 0L)) + think + 14, from = at; at += (long) (t.length() * speed);
        b.habits.types((int) (from - tick) - 8, (int) (at - from) + 8);
        queue.add(new Say(at, b.who.id, t, to));
        if (word != null && word.length() > 2 && to == null && rnd.nextInt(5) < 2) { at += 22 + rnd.nextInt(20); queue.add(new Say(at, b.who.id, "*" + word.toLowerCase(TR), null)); } // yazim hatasini gorup duzeltir
        busy.put(b.who.id, at); return at;
    }

    void tick() {
        tick++;
        while (!queue.isEmpty() && queue.peek().tick <= tick) {
            Say s = queue.poll(); Bot b = pl.bot(s.who); if (b == null || b.body.gone()) continue;
            if (s.to != null) b.player().performCommand("msg " + s.to + " " + s.text); else b.player().chat(s.text);
        }
        if (tick < nextIdle) return;
        boolean real = false; for (Player p : Bukkit.getOnlinePlayers()) if (PisanBots.real(p)) real = true;
        nextIdle = tick + 20L * (rnd.nextInt(10) < 3 ? 12 + rnd.nextInt(25) : 60 + rnd.nextInt(190)); // bazen pes pese, bazen uzun sessizlik
        List<Bot> l = ready(); if (l.isEmpty() || !real && !pl.debugging()) return;
        if (l.size() > 1 && rnd.nextInt(10) < 5) dialogue(l); else { Bot b = weighted(l); say(b, pick("dusunce", b, facts(b, null)), 0, null); }
    }
    private List<Bot> ready() { List<Bot> l = new ArrayList<>(); for (Bot b : pl.bots()) if (b.settled() && b.foe == null && !b.life.afk && b.until != Long.MAX_VALUE) l.add(b); return l; }
    private Bot weighted(List<Bot> l) { double sum = 0; for (Bot b : l) sum += b.who.chatty; double r = rnd.nextDouble() * sum; for (Bot b : l) if ((r -= b.who.chatty) <= 0) return b; return l.get(0); }

    /** Iki bot arasinda kisa konusma: A|B|A... Butun satirlarin gercekleri varsa yapilir. */
    private void dialogue(List<Bot> l) {
        Bot a = weighted(l); l = new ArrayList<>(l); l.remove(a); Bot c = weighted(l);
        chatBetween(a, c, lines.getOrDefault("sohbet", List.of()));
    }
    private void chatBetween(Bot a, Bot c, List<String> src) {
        Map<String, String> fa = facts(a, c.name()), fc = facts(c, a.name());
        List<String> d = new ArrayList<>(src); Collections.shuffle(d, rnd);
        for (String x : d) {
            if (used.contains(x)) continue;
            String[] p = x.split("\\|"); List<String> out = new ArrayList<>();
            for (int i = 0; i < p.length; i++) { String t = fill(p[i], i % 2 == 0 ? fa : fc); if (t == null) break; out.add(t); }
            if (out.size() < p.length) continue;
            remember(x); long at = tick;
            for (int i = 0; i < out.size(); i++) { Bot b = i % 2 == 0 ? a : c; busy.put(b.who.id, Math.max(at, busy.getOrDefault(b.who.id, 0L))); at = say(b, out.get(i), 10 + rnd.nextInt(45), null); }
            a.mem.bond(c.name(), 1); c.mem.bond(a.name(), 1); return;
        }
    }

    // ======================= anlar =======================
    void arrived(Bot b) {
        b.main(() -> {
            say(b, pick("selam", b, facts(b, null)), 30 + rnd.nextInt(80), null);
            List<Bot> l = ready(); l.remove(b); Collections.shuffle(l, rnd);
            for (int i = 0; i < Math.min(l.size(), rnd.nextInt(3)); i++) { Bot o = l.get(i); say(o, pick("hosgeldin", o, facts(o, b.name())), 120 + rnd.nextInt(120), null); }
        });
    }
    void leaving(Bot b) { say(b, pick("veda", b, facts(b, null)), 0, null); List<Bot> l = ready(); l.remove(b); if (!l.isEmpty() && rnd.nextInt(3) > 0) { Bot o = l.get(rnd.nextInt(l.size())); say(o, pick("gulegule", o, facts(o, b.name())), 60 + rnd.nextInt(60), null); } }
    void meet(Bot a, Bot o) { a.main(() -> chatBetween(a, o, lines.getOrDefault("bulusma", List.of()))); }

    /** Botun basindan bir sey gecti; bazen soyler. */
    void moment(Bot b, String what) {
        Runnable r = () -> {
            String[] w = what.split(":", 2); Integer ch = Map.of("elmas", 7, "basladi", 4, "bitti", 9, "krallik", 10, "savasilan", 10, "oldu", 7, "oldurdu", 9, "vurdu", 9, "gorev", 4, "katildi", 9).getOrDefault(w[0], Map.of("kurtardi", 7, "gitti", 6).get(w[0]));
            if (ch == null || rnd.nextInt(10) >= ch) return;
            Long t = momentAt.get(w[0] + b.name()); if (t != null && tick - t < 2400 && !w[0].equals("vurdu")) return; momentAt.put(w[0] + b.name(), tick);
            Map<String, String> f = facts(b, w[0].equals("oldurdu") || w[0].equals("vurdu") ? w[1] : null);
            if (w.length > 1) { f.put("ne", w[0].equals("savasilan") ? w[1] : nom(w[1])); f.put("neyi", acc(w[1])); }
            long at = say(b, pick("an." + w[0], b, f), 10 + rnd.nextInt(40), null);
            List<Bot> l = ready(); l.remove(b); if (l.isEmpty() || rnd.nextInt(10) > 4) return;
            Bot o = l.get(rnd.nextInt(l.size())); String s = pick("tepki." + w[0], o, facts(o, b.name())); if (s != null) say(o, s, (int) (at - tick) + 40 + rnd.nextInt(60), null);
        };
        if (Bukkit.isPrimaryThread()) r.run(); else b.main(r);
    }

    /** Tek satir: konuya uygun kalip varsa soyler. */
    void line(Bot b, String key, String other) { say(b, pick(key, b, facts(b, other)), 6 + rnd.nextInt(25), null); }

    // ======================= gercek oyuncularla =======================
    /** Gercek oyuncu dibine gelip yuzune bakiyor. */
    void near(Bot b, Player p) { line(b, "yakin", p.getName()); partner.put(p.getUniqueId(), b.who.id); partnerAt.put(p.getUniqueId(), tick); }
    private long aboutAt = -99999;
    /** Gercek oyuncunun basina gelen herkesin gordugu bir sey: olum, basarim. */
    void about(Player p, String key) {
        if (tick - aboutAt < 900 || rnd.nextInt(10) > 4) return; List<Bot> l = ready(); if (l.isEmpty()) return; aboutAt = tick;
        Bot b = weighted(l); say(b, pick(key, b, facts(b, p.getName())), 30 + rnd.nextInt(60), null);
    }
    static String plain(String text) {
        String s = text.toLowerCase(TR).replace('ı', 'i').replace('ş', 's').replace('ç', 'c').replace('ğ', 'g').replace('ü', 'u').replace('ö', 'o').replace('â', 'a');
        return " " + s.replaceAll("([a-z])\\1{2,}", "$1").replaceAll("[^a-z0-9?]+", " ").replace("?", " ? ").replaceAll(" {2,}", " ").trim() + " ";
    }

    /** Gercek oyuncu yazdi (pm: ozel mesaj attigi bot). Ana is parcaciginda. */
    void heard(Player p, String msg, Bot pm) {
        String t = plain(msg); List<Bot> all = new ArrayList<>(); for (Bot b : pl.bots()) if (b.settled() && !b.life.afk) all.add(b); if (pm != null && pm.life.afk) return; // basinda degil
        if (all.isEmpty() && pm == null) return;
        List<Bot> named = new ArrayList<>();
        for (Bot b : all) { String sn = plain(shortName(b.name())).trim(), full = plain(b.name()).trim(); if (t.matches(".* " + Pattern.quote(sn) + "(a|e|i|u|ya|ye|yi|yu|in|un|da|de|cim|cum|m)? .*") || t.contains(" " + full + " ")) named.add(b); }
        Bot who = pm; boolean addressed = pm != null || !named.isEmpty(); long now = tick;
        if (who == null && !named.isEmpty()) who = named.get(0);
        UUID last = partner.get(p.getUniqueId());
        if (who == null && last != null && now - partnerAt.getOrDefault(p.getUniqueId(), 0L) < 1300 && pl.bot(last) != null) { who = pl.bot(last); addressed = rnd.nextInt(10) < 8; }
        Topic tp = topic(t); String key = tp == null ? null : tp.id;
        boolean crowd = t.matches(".* (herkes|beyler|gencler|millet|arkadaslar|kimse|biri|birisi|kim|var mi|sa|selam|slm|merhaba|selamun|hey|gunaydin) .*");
        if (who == null) { if (key == null && !crowd && !t.contains("?") && rnd.nextInt(10) > 3) return; who = weighted(all); addressed = rnd.nextInt(10) < 9; }
        if (!addressed) return;
        answer(who, p, t, key, pm != null, 0);
        partner.put(p.getUniqueId(), who.who.id); partnerAt.put(p.getUniqueId(), now);
        if (pm == null && named.size() < 2 && crowd && all.size() > 1 && rnd.nextInt(10) < 6) { all.remove(who); Bot o = weighted(all); if (key != null && !key.equals("konu.bot")) answer(o, p, t, key, false, 60 + rnd.nextInt(80)); }
        else if (named.size() > 1) answer(named.get(1), p, t, key, false, 60 + rnd.nextInt(60));
    }
    private Topic topic(String t) { for (Topic x : topics) if (x.sign.matcher(t).find()) return x; return null; }

    private void answer(Bot b, Player p, String t, String key, boolean pm, int later) {
        Map<String, String> f = facts(b, p.getName()); String to = pm ? p.getName() : null;
        if (key != null && key.equals("konu.katil")) { // "beni kralliga al": gercekten davet eder
            Realm.K k = pl.realm.of(b.who.id); boolean can = k != null && k.leads(b.who.id) && pl.realm.of(p.getUniqueId()) == null && k.members().size() < 12;
            if (can) { say(b, pick("davet", b, f), 10 + later, to); pl.later(100 + later, () -> { if (!b.body.gone()) b.player().performCommand("krallik davet " + p.getName()); }); return; }
        }
        String s = key == null ? null : pick(key, b, f);
        if (key != null && lastTopic.containsKey(p.getUniqueId()) && s == null) key = null;
        if (s == null) {
            String prev = lastTopic.get(p.getUniqueId());
            if (prev != null && t.matches(".* (neden|niye|nasil|nasi|nicin) .*")) s = pick(prev, b, f);
            if (s == null) s = pick(t.contains("?") || t.matches(".* (mi|mu|kim|ne|nerde|nerede|kac|hangi|neden|niye|nasil) .*") ? "bilmem" : "gecistir", b, f);
        } else lastTopic.put(p.getUniqueId(), key);
        if (s == null) return;
        long at = say(b, s, 12 + rnd.nextInt(35) + later, to);
        b.mem.bond(p.getName(), rnd.nextInt(3) == 0 ? 1 : 0);
        String q = key != null && at - tick < 130 && rnd.nextInt(10) < 3 ? pick("sor" + key.substring(4), b, f) : null; // karsi soru
        if (q != null) say(b, q, 25, to);
    }
    /** Gercek oyuncu girdi: selam verirler. */
    void welcome(Player p) {
        List<Bot> l = ready(); if (l.isEmpty()) return; Collections.shuffle(l, rnd);
        for (int i = 0; i < Math.min(l.size(), 1 + rnd.nextInt(2)); i++) { Bot b = l.get(i); say(b, pick("hosgeldin", b, facts(b, p.getName())), 40 + rnd.nextInt(100), null); }
    }
}
