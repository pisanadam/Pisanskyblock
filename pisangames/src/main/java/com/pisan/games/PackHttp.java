package com.pisan.games;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.kyori.adventure.key.Key;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.logging.Logger;

/**
 * Kaynak paketlerini Minecraft portunun kendisinden HTTP ile sunar. Bazi oyuncularin internetinden
 * jsDelivr/GitHub'a ulasilamiyor (indirme takiliyor ya da FAILED_DOWNLOAD); ama oyuna baglandiklari
 * adres her zaman erisilebilir. Baglantinin ilk baytlari "GET " / "HEAD" ise istek burada cevaplanir,
 * degilse isleyici kendini kaldirir ve baglanti normal Minecraft baglantisi olarak devam eder.
 *
 * Sadece plugins/PisanGames/packs/ icindeki .zip dosyalari sunulur.
 */
public final class PackHttp extends ChannelInboundHandlerAdapter {
    private static final int MAX_HEADER = 8192;
    private static File dir;
    private static Logger log;

    private ByteBuf buf;

    /** Paper'in (API disi) kanal dinleyicisine reflection ile kaydolur. Basarisizsa false. */
    public static boolean install(PisanGames plugin) {
        dir = new File(plugin.getDataFolder(), "packs");
        dir.mkdirs();
        log = plugin.getLogger();
        try {
            Class<?> holder = Class.forName("io.papermc.paper.network.ChannelInitializeListenerHolder");
            Class<?> listener = Class.forName("io.papermc.paper.network.ChannelInitializeListener");
            Object l = Proxy.newProxyInstance(PackHttp.class.getClassLoader(), new Class<?>[]{listener}, (proxy, m, args) -> {
                if (m.getName().equals("afterInitChannel")) ((Channel) args[0]).pipeline().addFirst("pisan_pack_http", new PackHttp());
                else if (m.getName().equals("hashCode")) return System.identityHashCode(proxy);
                else if (m.getName().equals("equals")) return proxy == args[0];
                else if (m.getName().equals("toString")) return "PisanPackHttp";
                return null;
            });
            Key key = Key.key("pisangames", "pack_http");
            if ((boolean) holder.getMethod("hasListener", Key.class).invoke(null, key))
                holder.getMethod("removeListener", Key.class).invoke(null, key);
            holder.getMethod("addListener", Key.class, listener).invoke(null, key, l);
            return true;
        } catch (Throwable t) {
            log.warning("Paket HTTP sunucusu kurulamadi: " + t);
            return false;
        }
    }

    public static void uninstall() {
        try {
            Class<?> holder = Class.forName("io.papermc.paper.network.ChannelInitializeListenerHolder");
            holder.getMethod("removeListener", Key.class).invoke(null, Key.key("pisangames", "pack_http"));
        } catch (Throwable ignored) {}
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!(msg instanceof ByteBuf in)) { ctx.fireChannelRead(msg); return; }
        if (buf == null) {
            // ilk paket: HTTP degilse hemen cekil
            if (in.readableBytes() >= 4) {
                String head = in.toString(in.readerIndex(), 4, StandardCharsets.US_ASCII);
                if (!head.equals("GET ") && !head.equals("HEAD")) { pass(ctx, in); return; }
            } else if (in.readableBytes() > 0 && in.getByte(in.readerIndex()) != 'G' && in.getByte(in.readerIndex()) != 'H') {
                pass(ctx, in); return;
            }
            buf = Unpooled.buffer();
        }
        buf.writeBytes(in);
        in.release();
        String text = buf.toString(StandardCharsets.US_ASCII);
        if (buf.readableBytes() >= 4 && !text.startsWith("GET ") && !text.startsWith("HEAD")) {
            ByteBuf b = buf; buf = null; pass(ctx, b); return;
        }
        int end = text.indexOf("\r\n\r\n");
        if (end < 0) {
            if (buf.readableBytes() > MAX_HEADER) ctx.close();
            return;
        }
        buf.release(); buf = null;
        serve(ctx, text.substring(0, end));
    }

    private void pass(ChannelHandlerContext ctx, ByteBuf data) {
        try { logHandshake(ctx, data); } catch (Throwable ignored) {}
        ctx.pipeline().remove(this);
        ctx.fireChannelRead(data);
    }

    private void serve(ChannelHandlerContext ctx, String header) {
        String line = header.split("\r\n", 2)[0];
        String[] p = line.split(" ");
        boolean headOnly = p[0].equals("HEAD");
        String path = p.length > 1 ? p[1] : "/";
        int q = path.indexOf('?');
        if (q >= 0) path = path.substring(0, q);
        String name = path.startsWith("/") ? path.substring(1) : path;
        File f = name.matches("[A-Za-z0-9._-]{1,80}\\.zip") ? new File(dir, name) : null;
        String addr = String.valueOf(ctx.channel().remoteAddress());
        if (f == null || !f.isFile()) {
            byte[] body = "not found".getBytes(StandardCharsets.US_ASCII);
            ByteBuf out = Unpooled.wrappedBuffer(("HTTP/1.1 404 Not Found\r\nContent-Type: text/plain\r\nContent-Length: " + body.length
                    + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII), headOnly ? new byte[0] : body);
            log.info("Paket HTTP 404 " + path + " " + addr);
            ctx.writeAndFlush(out).addListener(ChannelFutureListener.CLOSE);
            return;
        }
        long len = f.length();
        ctx.write(Unpooled.wrappedBuffer(("HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Length: " + len
                + "\r\nCache-Control: public, max-age=31536000, immutable\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII)));
        log.info("Paket HTTP " + p[0] + " " + name + " (" + len / 1024 + " KB) " + addr);
        if (headOnly) { ctx.writeAndFlush(Unpooled.EMPTY_BUFFER).addListener(ChannelFutureListener.CLOSE); return; }
        ctx.writeAndFlush(new io.netty.channel.DefaultFileRegion(f, 0, len)).addListener(ChannelFutureListener.CLOSE);
    }

    /** Minecraft el sikismasi: giris/transfer ise baglanti kaydina yaz (sunucu listesi pingleri haric). */
    private static void logHandshake(ChannelHandlerContext ctx, ByteBuf b) {
        int[] i = {b.readerIndex()};
        varint(b, i); // paket uzunlugu
        if (varint(b, i) != 0) return;
        int proto = varint(b, i);
        int hl = varint(b, i);
        if (hl < 0 || hl > 255 || i[0] + hl + 2 > b.writerIndex()) return;
        String host = b.toString(i[0], hl, StandardCharsets.UTF_8);
        i[0] += hl + 2;
        int intent = varint(b, i);
        if (intent == 2 || intent == 3)
            ConnLog.write("tcp " + ctx.channel().remoteAddress() + " " + (intent == 3 ? "transfer" : "giris") + " protokol " + proto
                    + " host " + host.replace('\0', '|'));
    }

    private static int varint(ByteBuf b, int[] i) {
        int v = 0, n = 0;
        while (i[0] < b.writerIndex()) {
            byte x = b.getByte(i[0]++);
            v |= (x & 0x7F) << (7 * n++);
            if ((x & 0x80) == 0) return v;
            if (n > 5) return -1;
        }
        return -1;
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        if (buf != null) { buf.release(); buf = null; }
        super.channelInactive(ctx);
    }
}
