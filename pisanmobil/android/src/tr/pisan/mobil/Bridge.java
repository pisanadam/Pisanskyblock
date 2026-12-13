package tr.pisan.mobil;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

import org.json.JSONObject;

/**
 * Yerel köprü: eski internet relay'inin yaptığı her şeyi telefonun kendisi yapar.
 *  GET  /...                 → assets/web (istemci)
 *  WS   /tcp?host=&port=     → ham TCP (Minecraft sunucusuna doğrudan; SRV çözülür)
 *  ANY  /proxy?url=          → HTTPS vekil (Microsoft/Xbox/Mojang uçları CORS göndermez)
 *  GET  /mc/client.jar       → Mojang istemci jar'ı (piston'dan indirir, sha1 doğrular, önbelleğe alır)
 *  GET  /mc/asset?p=minecraft/sounds.json → Mojang varlık dizininden dosya (sesler), sha1 ile önbellekli
 *  GET  /mc/lang/tr_tr.json  → Türkçe dil dosyası (Mojang varlık dizininden)
 *  GET  /pack?url=&hash=     → sunucu kaynak paketi (sha1 adıyla önbellek)
 * Yalnızca 127.0.0.1'e bağlanır; dışarıdan erişilemez.
 */
public class Bridge extends Thread {
    static final String VERSION = "26.3";
    final Context ctx; final AssetManager am; final File cache; ServerSocket ss; int port;

    Bridge(Context c) throws IOException {
        ctx = c; am = c.getAssets(); cache = c.getFilesDir();
        for (int p : new int[] { 47731, 47732, 47733, 0 }) { try { ss = new ServerSocket(p, 50, InetAddress.getByName("127.0.0.1")); break; } catch (IOException e) { } }
        if (ss == null) throw new IOException("köprü portu açılamadı");
        port = ss.getLocalPort(); setDaemon(true); setName("pisan-bridge");
    }

    public void run() {
        while (!ss.isClosed()) {
            try { final Socket s = ss.accept(); new Thread(() -> handle(s), "pisan-req").start(); } catch (IOException e) { }
        }
    }

    // ------------------------------------------------------------------ HTTP
    static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream(); int c;
        while ((c = in.read()) >= 0) { if (c == '\n') break; if (c != '\r') b.write(c); }
        if (c < 0 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }
    static Map<String, String> query(String q) {
        Map<String, String> m = new HashMap<>(); if (q == null) return m;
        for (String kv : q.split("&")) { int i = kv.indexOf('='); try { if (i > 0) m.put(URLDecoder.decode(kv.substring(0, i), "UTF-8"), URLDecoder.decode(kv.substring(i + 1), "UTF-8")); } catch (Exception e) { } }
        return m;
    }

    void handle(Socket s) {
        try {
            s.setTcpNoDelay(true);
            InputStream in = new BufferedInputStream(s.getInputStream()); OutputStream out = s.getOutputStream();
            for (;;) {
                String line = readLine(in); if (line == null || line.isEmpty()) return;
                String[] rl = line.split(" "); if (rl.length < 2) return;
                String method = rl[0], target = rl[1];
                Map<String, String> h = new HashMap<>(); String l;
                while ((l = readLine(in)) != null && !l.isEmpty()) { int i = l.indexOf(':'); if (i > 0) h.put(l.substring(0, i).trim().toLowerCase(Locale.ROOT), l.substring(i + 1).trim()); }
                int qi = target.indexOf('?'); String path = qi < 0 ? target : target.substring(0, qi); Map<String, String> q = query(qi < 0 ? null : target.substring(qi + 1));
                byte[] body = new byte[0];
                if (h.containsKey("content-length")) { body = new byte[Integer.parseInt(h.get("content-length"))]; int o = 0; while (o < body.length) { int n = in.read(body, o, body.length - o); if (n < 0) break; o += n; } }
                if ("websocket".equalsIgnoreCase(h.get("upgrade")) && path.equals("/tcp")) { tcp(s, in, out, h, q); return; }
                if (method.equals("OPTIONS")) { send(out, 204, "text/plain", new byte[0]); continue; }
                switch (path) {
                    case "/proxy": proxy(out, method, q.get("url"), h, body); break;
                    case "/mc/ping": send(out, 200, "text/plain", "pisan".getBytes()); break;
                    case "/mc/client.jar": clientJar(out); break;
                    case "/mc/lang/tr_tr.json": lang(out, "tr_tr"); break;
                    case "/mc/asset": mcAsset(out, q.get("p")); break;
                    case "/pack": pack(out, q.get("url"), q.get("hash")); break;
                    default: asset(out, path);
                }
                out.flush();
            }
        } catch (Exception e) {
        } finally { try { s.close(); } catch (IOException e) { } }
    }

    static void head(OutputStream out, int code, String type, long len) throws IOException {
        String st = code == 200 ? "OK" : code == 204 ? "No Content" : code == 404 ? "Not Found" : "Status";
        String hd = "HTTP/1.1 " + code + " " + st + "\r\nContent-Type: " + type + "\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: *\r\nAccess-Control-Allow-Methods: GET, POST, OPTIONS\r\nAccess-Control-Allow-Private-Network: true\r\nCache-Control: no-store\r\n"
            + (len >= 0 ? "Content-Length: " + len + "\r\n" : "Connection: close\r\n") + "\r\n";
        out.write(hd.getBytes(StandardCharsets.UTF_8));
    }
    static void send(OutputStream out, int code, String type, byte[] b) throws IOException { head(out, code, type, b.length); out.write(b); }
    static void pipe(InputStream in, OutputStream out) throws IOException { byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) out.write(b, 0, n); }

    static String mime(String p) {
        if (p.endsWith(".html")) return "text/html; charset=utf-8"; if (p.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (p.endsWith(".css")) return "text/css"; if (p.endsWith(".json")) return "application/json"; if (p.endsWith(".png")) return "image/png";
        return "application/octet-stream";
    }
    void asset(OutputStream out, String path) throws IOException {
        if (path.equals("/")) path = "/index.html";
        if (path.contains("..")) { send(out, 404, "text/plain", "yok".getBytes()); return; }
        try (InputStream in = am.open("web" + path)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream(); pipe(in, b); send(out, 200, mime(path), b.toByteArray());
        } catch (FileNotFoundException e) { send(out, 404, "text/plain", "yok".getBytes()); }
    }

    // ------------------------------------------------------------------ HTTPS vekil
    void proxy(OutputStream out, String method, String url, Map<String, String> h, byte[] body) throws IOException {
        if (url == null || !url.startsWith("https://")) { send(out, 400, "text/plain", "url".getBytes()); return; }
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setInstanceFollowRedirects(true); c.setConnectTimeout(15000); c.setReadTimeout(30000);
        c.setRequestMethod(method.equals("POST") ? "POST" : "GET");
        c.setRequestProperty("User-Agent", "PisanMobil/1.0");
        for (String k : new String[] { "content-type", "authorization", "accept", "x-xbl-contract-version" }) if (h.containsKey(k)) c.setRequestProperty(k, h.get(k));
        if (method.equals("POST")) { c.setDoOutput(true); c.setFixedLengthStreamingMode(body.length); c.getOutputStream().write(body); }
        int code; try { code = c.getResponseCode(); } catch (IOException e) { send(out, 502, "text/plain", String.valueOf(e).getBytes()); return; }
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        ByteArrayOutputStream b = new ByteArrayOutputStream(); if (in != null) pipe(in, b);
        String ct = c.getContentType(); send(out, code, ct == null ? "application/octet-stream" : ct, b.toByteArray());
    }
    static byte[] get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(15000); c.setReadTimeout(60000); c.setRequestProperty("User-Agent", "PisanMobil/1.0");
        if (c.getResponseCode() >= 400) throw new IOException(url + " " + c.getResponseCode());
        ByteArrayOutputStream b = new ByteArrayOutputStream(); try (InputStream in = c.getInputStream()) { pipe(in, b); } return b.toByteArray();
    }
    static String hex(byte[] d) { StringBuilder sb = new StringBuilder(); for (byte x : d) sb.append(String.format("%02x", x)); return sb.toString(); }

    // ------------------------------------------------------------------ Mojang dosyaları
    JSONObject versionJson() throws Exception {
        File f = new File(cache, "version-" + VERSION + ".json");
        if (f.exists()) return new JSONObject(new String(readAll(f), StandardCharsets.UTF_8));
        JSONObject man = new JSONObject(new String(get("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"), StandardCharsets.UTF_8));
        org.json.JSONArray vs = man.getJSONArray("versions"); String url = null;
        for (int i = 0; i < vs.length(); i++) if (vs.getJSONObject(i).getString("id").equals(VERSION)) url = vs.getJSONObject(i).getString("url");
        if (url == null) throw new IOException("sürüm bulunamadı: " + VERSION);
        byte[] v = get(url); writeAll(f, v); return new JSONObject(new String(v, StandardCharsets.UTF_8));
    }
    static byte[] readAll(File f) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(); try (InputStream in = new FileInputStream(f)) { pipe(in, b); } return b.toByteArray(); }
    static void writeAll(File f, byte[] d) throws IOException { File t = new File(f.getPath() + ".tmp"); try (OutputStream o = new FileOutputStream(t)) { o.write(d); } t.renameTo(f); }

    void clientJar(OutputStream out) throws Exception {
        File f = new File(cache, "client-" + VERSION + ".jar");
        if (f.exists()) { head(out, 200, "application/java-archive", f.length()); try (InputStream in = new FileInputStream(f)) { pipe(in, out); } return; }
        JSONObject cl = versionJson().getJSONObject("downloads").getJSONObject("client");
        String url = cl.getString("url"), sha = cl.getString("sha1");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(); c.setConnectTimeout(15000); c.setReadTimeout(60000);
        long len = c.getContentLengthLong();
        head(out, 200, "application/java-archive", len);
        File t = new File(cache, "client.part"); MessageDigest md = MessageDigest.getInstance("SHA-1");
        try (InputStream in = c.getInputStream(); OutputStream fo = new FileOutputStream(t)) {
            byte[] b = new byte[65536]; int n; while ((n = in.read(b)) > 0) { fo.write(b, 0, n); md.update(b, 0, n); out.write(b, 0, n); }
        }
        if (hex(md.digest()).equals(sha)) t.renameTo(f); else t.delete();
    }
    void lang(OutputStream out, String code) throws Exception {
        File f = new File(cache, "lang-" + code + "-" + VERSION + ".json");
        if (!f.exists()) {
            JSONObject v = versionJson(); String idxUrl = v.getJSONObject("assetIndex").getString("url");
            File fi = new File(cache, "assets-" + v.getJSONObject("assetIndex").getString("id") + ".json");
            if (!fi.exists()) writeAll(fi, get(idxUrl));
            JSONObject o = new JSONObject(new String(readAll(fi), StandardCharsets.UTF_8)).getJSONObject("objects").optJSONObject("minecraft/lang/" + code + ".json");
            if (o == null) { send(out, 404, "text/plain", "yok".getBytes()); return; }
            String hash = o.getString("hash");
            byte[] d = get("https://resources.download.minecraft.net/" + hash.substring(0, 2) + "/" + hash);
            if (!hex(MessageDigest.getInstance("SHA-1").digest(d)).equals(hash)) throw new IOException("dil dosyası bozuk");
            writeAll(f, d);
        }
        send(out, 200, "application/json", readAll(f));
    }
    JSONObject assetObjects;
    synchronized JSONObject assetObjects() throws Exception {
        if (assetObjects == null) {
            JSONObject v = versionJson(); String idxUrl = v.getJSONObject("assetIndex").getString("url");
            File fi = new File(cache, "assets-" + v.getJSONObject("assetIndex").getString("id") + ".json");
            if (!fi.exists()) writeAll(fi, get(idxUrl));
            assetObjects = new JSONObject(new String(readAll(fi), StandardCharsets.UTF_8)).getJSONObject("objects");
        }
        return assetObjects;
    }
    void mcAsset(OutputStream out, String name) throws Exception {
        if (name == null || !name.matches("[a-z0-9_./-]+") || name.contains("..")) { send(out, 400, "text/plain", "ad".getBytes()); return; }
        JSONObject o = assetObjects().optJSONObject(name);
        if (o == null) { send(out, 404, "text/plain", "yok".getBytes()); return; }
        String hash = o.getString("hash");
        File dir = new File(cache, "objects"); dir.mkdirs();
        File f = new File(dir, hash);
        if (!f.exists()) {
            byte[] d = get("https://resources.download.minecraft.net/" + hash.substring(0, 2) + "/" + hash);
            if (!hex(MessageDigest.getInstance("SHA-1").digest(d)).equals(hash)) { send(out, 502, "text/plain", "bozuk".getBytes()); return; }
            writeAll(f, d);
        }
        send(out, 200, name.endsWith(".ogg") ? "audio/ogg" : "application/json", readAll(f));
    }
    void pack(OutputStream out, String url, String hash) throws Exception {
        if (url == null) { send(out, 400, "text/plain", "url".getBytes()); return; }
        File dir = new File(cache, "packs"); dir.mkdirs();
        String name = hash != null && hash.matches("[0-9a-f]{40}") ? hash : hex(MessageDigest.getInstance("SHA-1").digest(url.getBytes(StandardCharsets.UTF_8)));
        File f = new File(dir, name + ".zip");
        if (!f.exists()) {
            byte[] d = get(url);
            if (hash != null && hash.matches("[0-9a-f]{40}") && !hex(MessageDigest.getInstance("SHA-1").digest(d)).equals(hash)) { send(out, 502, "text/plain", "paket sha1 uyuşmuyor".getBytes()); return; }
            writeAll(f, d);
            // önbellek sınırı: en eski paketleri sil (toplam 400 MB)
            File[] all = dir.listFiles(); long tot = 0; if (all != null) { Arrays.sort(all, (a, b) -> Long.compare(b.lastModified(), a.lastModified())); for (File x : all) { tot += x.length(); if (tot > 400L << 20) x.delete(); } }
        }
        f.setLastModified(System.currentTimeMillis());
        head(out, 200, "application/zip", f.length()); try (InputStream in = new FileInputStream(f)) { pipe(in, out); }
    }

    // ------------------------------------------------------------------ WebSocket ↔ TCP
    void tcp(Socket s, InputStream in, OutputStream out, Map<String, String> h, Map<String, String> q) throws Exception {
        String acc = android.util.Base64.encodeToString(MessageDigest.getInstance("SHA-1").digest((h.get("sec-websocket-key") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.UTF_8)), android.util.Base64.NO_WRAP);
        String host = q.get("host"); int port = Integer.parseInt(q.containsKey("port") ? q.get("port") : "25565");
        Socket t = new Socket();
        try {
            InetSocketAddress addr = resolve(host, port);
            t.connect(addr, 10000);
        } catch (Exception e) {
            out.write(("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\n\r\n").getBytes()); out.flush(); return;
        }
        t.setTcpNoDelay(true);
        out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + acc + "\r\n\r\n").getBytes(StandardCharsets.UTF_8)); out.flush();
        final OutputStream wsOut = out; final InputStream tin = t.getInputStream(); final OutputStream tout = t.getOutputStream();
        Thread down = new Thread(() -> {
            byte[] b = new byte[65536]; int n;
            try { while ((n = tin.read(b)) > 0) frame(wsOut, 2, b, n); } catch (IOException e) { }
            try { frame(wsOut, 8, new byte[0], 0); } catch (IOException e) { }
            try { s.close(); } catch (IOException e) { }
        }, "pisan-tcp-down");
        down.start();
        try {
            DataInputStream din = new DataInputStream(in);
            for (;;) {
                int b0 = din.readUnsignedByte(), b1 = din.readUnsignedByte(), op = b0 & 15; long len = b1 & 127;
                if (len == 126) len = din.readUnsignedShort(); else if (len == 127) len = din.readLong();
                byte[] mk = null; if ((b1 & 0x80) != 0) { mk = new byte[4]; din.readFully(mk); }
                byte[] p = new byte[(int) len]; din.readFully(p); if (mk != null) for (int i = 0; i < p.length; i++) p[i] ^= mk[i & 3];
                if (op == 8) break;
                if (op == 9) { frame(wsOut, 10, p, p.length); continue; }
                if (op == 2 || op == 0) tout.write(p);
            }
        } catch (IOException e) {
        } finally { try { t.close(); } catch (IOException e) { } }
    }
    static void frame(OutputStream out, int op, byte[] d, int n) throws IOException {
        synchronized (out) {
            if (n < 126) out.write(new byte[] { (byte) (0x80 | op), (byte) n });
            else if (n < 65536) out.write(new byte[] { (byte) (0x80 | op), 126, (byte) (n >> 8), (byte) n });
            else { byte[] hd = new byte[10]; hd[0] = (byte) (0x80 | op); hd[1] = 127; for (int i = 0; i < 8; i++) hd[9 - i] = (byte) ((long) n >> (8 * i)); out.write(hd); }
            out.write(d, 0, n); out.flush();
        }
    }

    // Minecraft SRV kaydı: _minecraft._tcp.<host> (Android'de SRV API'si olmadığı için küçük bir DNS istemcisi)
    static InetSocketAddress resolve(String host, int port) {
        boolean ip = host.matches("[0-9.]+") || host.contains(":");
        if (port == 25565 && !ip) {
            for (String dns : new String[] { "1.1.1.1", "8.8.8.8" }) {
                try { String[] r = srv("_minecraft._tcp." + host, dns); if (r != null) return new InetSocketAddress(r[0], Integer.parseInt(r[1])); else break; } catch (Exception e) { }
            }
        }
        return new InetSocketAddress(host, port);
    }
    static String[] srv(String name, String server) throws IOException {
        ByteArrayOutputStream q = new ByteArrayOutputStream(); int id = new Random().nextInt(65535);
        q.write(new byte[] { (byte) (id >> 8), (byte) id, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0 });
        for (String p : name.split("\\.")) { byte[] b = p.getBytes(StandardCharsets.US_ASCII); q.write(b.length); q.write(b); }
        q.write(new byte[] { 0, 0, 33, 0, 1 });
        DatagramSocket ds = new DatagramSocket(); ds.setSoTimeout(2000);
        try {
            byte[] qq = q.toByteArray(); ds.send(new DatagramPacket(qq, qq.length, InetAddress.getByName(server), 53));
            byte[] r = new byte[1500]; DatagramPacket rp = new DatagramPacket(r, r.length); ds.receive(rp);
            int an = ((r[6] & 255) << 8) | (r[7] & 255); int o = 12;
            o = skipName(r, o) + 4;
            for (int i = 0; i < an; i++) {
                o = skipName(r, o); int type = ((r[o] & 255) << 8) | (r[o + 1] & 255); int rdl = ((r[o + 8] & 255) << 8) | (r[o + 9] & 255); o += 10;
                if (type == 33) { int prt = ((r[o + 4] & 255) << 8) | (r[o + 5] & 255); String tgt = readName(r, o + 6); return new String[] { tgt, String.valueOf(prt) }; }
                o += rdl;
            }
            return null;
        } finally { ds.close(); }
    }
    static int skipName(byte[] r, int o) { while (true) { int l = r[o] & 255; if (l == 0) return o + 1; if ((l & 0xc0) == 0xc0) return o + 2; o += l + 1; } }
    static String readName(byte[] r, int o) {
        StringBuilder sb = new StringBuilder(); int guard = 0;
        while (guard++ < 64) { int l = r[o] & 255; if (l == 0) break; if ((l & 0xc0) == 0xc0) { o = ((l & 0x3f) << 8) | (r[o + 1] & 255); continue; } if (sb.length() > 0) sb.append('.'); sb.append(new String(r, o + 1, l, StandardCharsets.US_ASCII)); o += l + 1; }
        return sb.toString();
    }
}
