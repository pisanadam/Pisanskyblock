import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Pisan Games'in tum sunucularini tek bilgisayarda calistirir. Eklentiler exaroton yerine buradaki kucuk API'ye baglanir
 * (paketle.py jar'lardaki adresi degistirir): lobiden secilen sunucu o an acilir, bos kalinca kapanir. Canli sunuculara dokunmaz.
 */
public final class PisanYerel {
    static final int API = 25580;
    static final Path KOK = Path.of("").toAbsolutePath(), SUNUCU = KOK.resolve("sunucular"), KAYIT = KOK.resolve("kayitlar");
    static final Properties AYAR = new Properties();
    static final Map<String, Srv> ID = new LinkedHashMap<>(), AD = new LinkedHashMap<>();
    static volatile boolean kapaniyor;

    /** Paper/Velocity indirmeleri: ad, adres, sha256. */
    static final String[][] INDIR = {
        {"paper-26.3.jar", "https://fill-data.papermc.io/v1/objects/4f241ca112ac83c862ef6ccb06fa9b6f89a2e65a3ca20d0d3e0ab90815683a80/paper-26.3-278.jar", "4f241ca112ac83c862ef6ccb06fa9b6f89a2e65a3ca20d0d3e0ab90815683a80"},
        {"paper-1.20.1.jar", "https://fill-data.papermc.io/v1/objects/234a9b32098100c6fc116664d64e36ccdb58b5b649af0f80bcccb08b0255eaea/paper-1.20.1-196.jar", "234a9b32098100c6fc116664d64e36ccdb58b5b649af0f80bcccb08b0255eaea"},
        {"paper-1.8.8.jar", "https://fill-data.papermc.io/v1/objects/7ff6d2cec671ef0d95b3723b5c92890118fb882d73b7f8fa0a2cd31d97c55f86/paper-1.8.8-445.jar", "7ff6d2cec671ef0d95b3723b5c92890118fb882d73b7f8fa0a2cd31d97c55f86"},
        {"velocity.jar", "https://fill-data.papermc.io/v1/objects/85be73b90f295acd8d5d45a00ad10bac791d4b72b7554172612a89565ebaaa8f/velocity-4.3.0-44.jar", "85be73b90f295acd8d5d45a00ad10bac791d4b72b7554172612a89565ebaaa8f"}};

    static final class Srv {
        final String ad, id, baslik, jar; final int port, bellek; final boolean velocity;
        volatile Process p; volatile int durum; volatile int oyuncu; volatile long bosta = System.currentTimeMillis(), acildi;
        Srv(String ad, String id, String baslik, String jar, int port, int bellek) {
            this.ad = ad; this.id = id; this.baslik = baslik; this.jar = jar; this.port = port; this.bellek = bellek; this.velocity = jar.startsWith("velocity");
            ID.put(id, this); AD.put(ad, this);
        }
        /** Yalniz kendi bilgisayarindan erisilir; "adres" degistirilirse aga acilir. PvP'nin arkasindaki ikisi hep iceride. */
        String dinle() { return adres().equals("localhost") || ad.equals("modern") || ad.equals("legacy") ? "127.0.0.1" : velocity ? "0.0.0.0" : ""; }

        synchronized void baslat() throws IOException {
            if (kapaniyor || p != null && p.isAlive()) return;
            try (ServerSocket s = new ServerSocket()) { s.bind(new InetSocketAddress("127.0.0.1", port)); }
            catch (IOException e) { durum = 7; yaz("! " + baslik + " açılamadı: " + port + " portunu başka bir program kullanıyor."); return; }
            yerAc(this);
            Path d = SUNUCU.resolve(ad); durum = 2; bosta = System.currentTimeMillis(); oyuncu = 0;
            if (velocity) degis(d.resolve("velocity.toml"), "(?m)^bind = .*", "bind = \"" + dinle() + ":" + port + "\"");
            else { degis(d.resolve("server.properties"), "(?m)^server-port=.*", "server-port=" + port); degis(d.resolve("server.properties"), "(?m)^server-ip=.*", "server-ip=" + dinle()); }
            String mb = AYAR.getProperty("bellek." + ad, String.valueOf(bellek));
            List<String> c = new ArrayList<>(List.of(java(), "-Xms256M", "-Xmx" + mb + "M", "-XX:+UseG1GC", "-XX:G1PeriodicGCInterval=60000", "-XX:MinHeapFreeRatio=10", "-XX:MaxHeapFreeRatio=30", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
                "-DPaper.IgnoreJavaVersion=true", "-Dterminal.jline=false", "-Dterminal.ansi=false", "--enable-native-access=ALL-UNNAMED",
                "--add-opens=java.base/java.lang=ALL-UNNAMED", "--add-opens=java.base/java.net=ALL-UNNAMED", "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED", "--add-opens=java.base/java.util=ALL-UNNAMED",
                "-jar", d.relativize(KOK.resolve("motor").resolve(jar)).toString())); // goreli yol: klasor adinda Turkce harf olsa da calisir
            if (!velocity) c.add("nogui");
            ProcessBuilder b = new ProcessBuilder(c).directory(d.toFile()).redirectErrorStream(true);
            b.environment().remove("JAVA_TOOL_OPTIONS"); b.environment().remove("_JAVA_OPTIONS");
            yaz("» " + baslik + " açılıyor... (ilk açılış birkaç dakika sürebilir)");
            Process q = p = b.start(); long t0 = System.currentTimeMillis();
            Thread.ofPlatform().daemon().start(() -> {
                try (BufferedReader r = q.inputReader(StandardCharsets.UTF_8); BufferedWriter w = Files.newBufferedWriter(KAYIT.resolve(ad + ".log"))) {
                    for (String l; (l = r.readLine()) != null; ) {
                        w.write(l); w.newLine(); w.flush();
                        if (durum == 2 && l.contains("Done (")) {
                            durum = 1; acildi = bosta = System.currentTimeMillis();
                            yaz("✔ " + baslik + " açık (" + (System.currentTimeMillis() - t0) / 1000 + " sn)" + (ad.equals("lobi") ? "\n\n   Minecraft'ta sunucu adresi:  " + adres() + "\n" : ""));
                        }
                    }
                } catch (IOException ignored) {}
                boolean bekleniyordu = durum == 3 || kapaniyor; durum = bekleniyordu ? 0 : 7; oyuncu = 0;
                if (!kapaniyor) yaz(bekleniyordu ? "■ " + baslik + " kapandı." : "! " + baslik + " beklenmedik şekilde kapandı. Ayrıntı: kayitlar/" + ad + ".log");
            });
        }
        void komut(String k) { Process q = p; if (q == null || !q.isAlive()) return; try { q.getOutputStream().write((k + "\n").getBytes(StandardCharsets.UTF_8)); q.getOutputStream().flush(); } catch (IOException ignored) {} }
        void durdur() { if (p != null && p.isAlive()) { durum = 3; komut(velocity ? "shutdown" : "stop"); } }
    }

    /** PvP uc sunucudan olusur; digerleri tek basina. */
    static String grup(Srv s) { return s.ad.equals("modern") || s.ad.equals("legacy") ? "pvp" : s.ad; }
    static boolean acik(Srv s) { return s.durum == 1 || s.durum == 2; }

    /** Ayni anda en fazla kac oyun acik kalsin: ayarda sayi yoksa bilgisayarin bellegine gore. */
    static int sinir() {
        try { return Math.max(1, Integer.parseInt(AYAR.getProperty("ayni-anda-oyun", "otomatik").trim())); } catch (NumberFormatException e) { /* otomatik */ }
        long gb = Math.round(((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize() / 1e9);
        return gb < 10 ? 1 : gb < 14 ? 2 : gb < 24 ? 3 : 7;
    }

    /** Yeni oyun acilirken sinir doluysa en uzun suredir bos olani kapatir; oyuncusu olana dokunmaz. */
    static synchronized void yerAc(Srv yeni) {
        if (yeni.ad.equals("lobi")) return;
        Map<String, Long> bos = new HashMap<>(); Set<String> acik = new HashSet<>(); long n = System.currentTimeMillis();
        for (Srv s : AD.values()) if (!s.ad.equals("lobi") && acik(s) && !grup(s).equals(grup(yeni))) {
            acik.add(grup(s)); int k = s.durum == 1 ? oyuncuSay(s.port) : 1;
            bos.merge(grup(s), k > 0 || n - s.acildi < 30_000 ? Long.MAX_VALUE : s.bosta, Math::max);
        }
        for (int fazla = acik.size() + 1 - sinir(); fazla > 0; fazla--) {
            var e = bos.entrySet().stream().min(Map.Entry.comparingByValue()).orElse(null);
            if (e == null || e.getValue() == Long.MAX_VALUE) return;
            bos.remove(e.getKey()); yaz("  Bellek için boş duran " + AD.get(e.getKey()).baslik + " kapatılıyor.");
            for (Srv s : AD.values()) if (grup(s).equals(e.getKey())) s.durdur();
        }
    }

    static String adres() { return AYAR.getProperty("adres", "localhost").trim(); }
    static synchronized void yaz(String s) { System.out.println(s); }
    static String java() { return Path.of(System.getProperty("java.home"), "bin", File.separatorChar == '\\' ? "java.exe" : "java").toString(); }
    static void degis(Path f, String re, String yeni) throws IOException {
        Files.writeString(f, Files.readString(f).replaceAll(re, java.util.regex.Matcher.quoteReplacement(yeni)));
    }
    static String rastgele() { byte[] b = new byte[32]; new SecureRandom().nextBytes(b); return HexFormat.of().formatHex(b); }

    static String sha256(Path f) throws Exception {
        MessageDigest m = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(f)) { byte[] b = new byte[1 << 16]; for (int n; (n = in.read(b)) > 0; ) m.update(b, 0, n); }
        return HexFormat.of().formatHex(m.digest());
    }

    static void indir(Path hedef, String url, String sha) throws Exception {
        if (Files.exists(hedef) && sha256(hedef).equals(sha)) return;
        Files.createDirectories(hedef.getParent()); yaz("↓ indiriliyor: " + hedef.getFileName());
        Path t = hedef.resolveSibling(hedef.getFileName() + ".indiriliyor"); Exception son = null;
        for (int i = 0; i < 4; i++) try {
            HttpResponse<Path> r = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(java.time.Duration.ofSeconds(20)).build()
                .send(HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "PisanYerel/1.0").build(), HttpResponse.BodyHandlers.ofFile(t));
            if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode());
            if (!sha256(t).equals(sha)) throw new IOException("dosya bozuk indi");
            Files.move(t, hedef, StandardCopyOption.REPLACE_EXISTING); return;
        } catch (IOException e) { son = e; Thread.sleep(2000); }
        throw new IOException(hedef.getFileName() + " indirilemedi (" + son.getMessage() + "). İnternetini kontrol edip tekrar çalıştır.");
    }

    /** Ilk acilis: ortak jar'lari yerlerine kopyalar, bu bilgisayara ozel gizli anahtarlari uretir. */
    static void kur() throws Exception {
        Path isaret = KOK.resolve("motor/kuruldu.txt");
        for (String l : Files.readAllLines(KOK.resolve("motor/ortak.txt"))) {
            int i = l.indexOf(' '); if (i < 0) continue;
            Path h = KOK.resolve(l.substring(i + 1)); if (Files.exists(h)) continue;
            Files.createDirectories(h.getParent()); Files.copy(KOK.resolve("motor/ortak").resolve(l.substring(0, i)), h);
        }
        if (Files.exists(isaret)) return;
        String bilet = rastgele(), koruma = rastgele();
        for (String l : Files.readAllLines(KOK.resolve("motor/anahtarli.txt"))) {
            if (l.isBlank()) continue;
            Path f = KOK.resolve(l); Files.writeString(f, Files.readString(f).replace("@BILET@", bilet).replace("@KORUMA@", koruma));
        }
        Files.writeString(isaret, "Bu dosyayi silme.\n");
    }

    static void eula(BufferedReader in) throws IOException {
        Path f = KOK.resolve("eula.txt");
        if (!Files.exists(f) || !Files.readString(f).contains("eula=true")) {
            yaz("Minecraft sunucusu açmak için Mojang'ın kullanım sözleşmesini kabul etmen gerekir:\n  https://aka.ms/MinecraftEULA\nKabul ediyorsan E yazıp Enter'a bas:");
            String c = in.readLine();
            if (c == null || !c.trim().toLowerCase(Locale.ROOT).startsWith("e")) { yaz("Kabul edilmedi, kapanıyor."); System.exit(0); }
            Files.writeString(f, "eula=true\n");
        }
        for (Srv s : AD.values()) if (!s.velocity) Files.writeString(SUNUCU.resolve(s.ad).resolve("eula.txt"), "eula=true\n");
    }

    static String json(Srv s) {
        // eklentiler PvP'yi ancak arkasindaki iki sunucu da aciksa kullanir (lobi ayarindaki "requires")
        return "{\"success\":true,\"error\":null,\"data\":{\"id\":\"" + s.id + "\",\"name\":\"" + s.baslik + "\",\"address\":\"" + adres() + ":" + s.port + "\",\"host\":\"" + adres()
            + "\",\"port\":" + s.port + ",\"status\":" + s.durum + ",\"players\":{\"max\":100,\"count\":" + s.oyuncu + ",\"list\":[]}}}";
    }

    static void api() throws IOException {
        HttpServer h = HttpServer.create(new InetSocketAddress("127.0.0.1", API), 50);
        h.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        h.createContext("/v1/servers/", x -> {
            x.getRequestBody().readAllBytes();
            String[] a = x.getRequestURI().getPath().substring("/v1/servers/".length()).split("/");
            Srv s = ID.get(a[0]); int kod = 200; String c;
            if (s == null) { kod = 404; c = "{\"success\":false,\"error\":\"yok\",\"data\":null}"; }
            else {
                if (a.length > 1 && a[1].equals("start")) s.baslat();
                c = a.length > 1 ? "{\"success\":true,\"error\":null,\"data\":null}" : json(s);
            }
            byte[] b = c.getBytes(StandardCharsets.UTF_8); x.getResponseHeaders().set("Content-Type", "application/json"); x.sendResponseHeaders(kod, b.length); x.getResponseBody().write(b); x.close();
        });
        h.start();
    }

    // ---- sunucu listesi sorgusu: bos sunucuyu kapatmak icin oyuncu sayisi
    static void vi(ByteArrayOutputStream o, int v) { while ((v & ~127) != 0) { o.write(v & 127 | 128); v >>>= 7; } o.write(v); }
    static int vi(DataInputStream in) throws IOException { int v = 0; for (int i = 0; i < 35; i += 7) { int b = in.readUnsignedByte(); v |= (b & 127) << i; if (b < 128) break; } return v; }
    static int oyuncuSay(int port) {
        try (Socket s = new Socket()) {
            s.setSoTimeout(4000); s.connect(new InetSocketAddress("127.0.0.1", port), 2000);
            ByteArrayOutputStream p = new ByteArrayOutputStream(); vi(p, 0); vi(p, 47); byte[] a = "localhost".getBytes(); vi(p, a.length); p.write(a); p.write(port >> 8); p.write(port); vi(p, 1);
            ByteArrayOutputStream o = new ByteArrayOutputStream(); vi(o, p.size()); p.writeTo(o); vi(o, 1); vi(o, 0); s.getOutputStream().write(o.toByteArray());
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream())); vi(in); vi(in); byte[] b = new byte[vi(in)]; in.readFully(b);
            var m = java.util.regex.Pattern.compile("\"online\"\\s*:\\s*(\\d+)").matcher(new String(b, StandardCharsets.UTF_8));
            return m.find() ? Integer.parseInt(m.group(1)) : -1;
        } catch (IOException e) { return -1; }
    }

    static void bekci() {
        long sinir = Long.parseLong(AYAR.getProperty("bosta-kapat-dakika", "10").trim()) * 60_000L;
        while (!kapaniyor) {
            try { Thread.sleep(15_000); } catch (InterruptedException e) { return; }
            long n = System.currentTimeMillis();
            for (Srv s : AD.values()) if (s.durum == 1) { int k = oyuncuSay(s.port); if (k >= 0) s.oyuncu = k; if (s.oyuncu > 0) s.bosta = n; }
            Srv pvp = AD.get("pvp"); // arkadakiler proxy ile birlikte yasar
            if (pvp.durum == 1 || pvp.durum == 2) for (String a : List.of("modern", "legacy")) AD.get(a).bosta = Math.max(AD.get(a).bosta, pvp.bosta);
            if (sinir > 0) for (Srv s : AD.values()) if (s.durum == 1 && !s.ad.equals("lobi") && n - s.bosta > sinir) { yaz("  " + s.baslik + " uzun süredir boş, kapatılıyor (bellek boşalsın)."); s.durdur(); }
        }
    }

    static void kapat() {
        if (kapaniyor) return;
        kapaniyor = true; yaz("Sunucular kaydedilip kapatılıyor...");
        for (Srv s : AD.values()) s.durdur();
        for (Srv s : AD.values()) try { if (s.p != null && !s.p.waitFor(40, TimeUnit.SECONDS)) s.p.destroyForcibly(); } catch (InterruptedException ignored) {}
        yaz("Kapandı.");
    }

    static void yardim() {
        yaz("Komutlar:  durum | baslat <ad> | durdur <ad> | hepsini-ac | op <oyuncu> | <ad>: <sunucu komutu> | kapat\nAdlar:     " + String.join(", ", AD.keySet()));
    }

    public static void main(String[] z) throws Exception {
        try (Reader r = Files.newBufferedReader(KOK.resolve("ayar.txt"))) { AYAR.load(r); }
        new Srv("lobi", "kYqtelwqpRHsIbWp", "Lobi", "paper-26.3.jar", 25565, 1024);
        new Srv("pvp", "TAZFy4OoHMvlc9Uz", "Pisan PvP", "velocity.jar", 25566, 512);
        new Srv("modern", "rXCwX8k1YmYNqRAi", "PvP güncel", "paper-26.3.jar", 25567, 2048);
        new Srv("legacy", "jjIPSedKM9u4zEiX", "PvP 1.8", "paper-1.8.8.jar", 25568, 1024);
        new Srv("strike", "K1WJHdOKTONcaA7J", "Pisan Strike", "paper-26.3.jar", 25569, 2048);
        new Srv("arcade", "xuMhF1XZV8vWE3x5", "Pisan Arcade", "paper-26.3.jar", 25570, 2048);
        new Srv("skyblock", "xSQJtk6ig0N4wEgt", "Skyblock ve SMP", "paper-26.3.jar", 25571, 2048);
        new Srv("lig", "1KthvwLvVD1EMKRZ", "Pisan SF League", "paper-1.20.1.jar", 25572, 1024);
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        yaz("=== PİSAN GAMES (yerel) ===");
        try {
            try { api(); } catch (BindException e) { yaz("Pisan Games zaten açık görünüyor (öteki pencereye bak)."); return; }
            eula(in); Files.createDirectories(KAYIT); kur();
            for (String[] d : INDIR) indir(KOK.resolve("motor").resolve(d[0]), d[1], d[2]);
        } catch (IOException e) { yaz("HATA: " + e.getMessage()); System.exit(1); }
        Runtime.getRuntime().addShutdownHook(new Thread(PisanYerel::kapat));
        AD.get("lobi").baslat(); Thread.ofPlatform().daemon().start(PisanYerel::bekci);
        yaz("Lobiden bir oyuna tıklayınca o sunucu kendiliğinden açılır."); yardim();
        for (String l; (l = in.readLine()) != null; ) {
            l = l.trim(); String[] a = l.split("\\s+", 2); int i = l.indexOf(':');
            if (l.isEmpty()) continue;
            if (l.equalsIgnoreCase("kapat")) break;
            else if (l.equalsIgnoreCase("durum")) for (Srv s : AD.values()) yaz(String.format("  %-9s port %d  %s%s", s.ad, s.port, switch (s.durum) { case 1 -> "açık"; case 2 -> "açılıyor"; case 3 -> "kapanıyor"; case 7 -> "çöktü"; default -> "kapalı"; }, s.durum == 1 ? ", " + s.oyuncu + " oyuncu" : ""));
            else if (l.equalsIgnoreCase("hepsini-ac")) for (Srv s : AD.values()) s.baslat();
            else if (a.length == 2 && a[0].equals("baslat") && AD.containsKey(a[1])) { AD.get(a[1]).baslat(); if (a[1].equals("pvp")) { AD.get("modern").baslat(); AD.get("legacy").baslat(); } }
            else if (a.length == 2 && a[0].equals("durdur") && AD.containsKey(a[1])) AD.get(a[1]).durdur();
            else if (a.length == 2 && a[0].equals("op")) { for (Srv s : AD.values()) if (!s.velocity) s.komut(l); yaz("  Açık sunucularda op verildi. Kapalı olanlar açılınca tekrar yaz."); }
            else if (i > 0 && AD.containsKey(l.substring(0, i).trim())) { AD.get(l.substring(0, i).trim()).komut(l.substring(i + 1).trim()); yaz("  gönderildi; cevap kayitlar/" + l.substring(0, i).trim() + ".log içinde"); }
            else yardim();
        }
        kapat(); System.exit(0);
    }
}
