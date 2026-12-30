package com.pisan.bots;

import java.util.*;

/** Bir botun degismeyen kimligi (botlar.txt satiri). */
final class Persona {
    final String name;
    /** Birlikte takildigi cevre: ayni cevredekiler ayni krallikta toplanir. */
    final String circle;
    /** Krallik kuracaksa adi ve etiketi, degilse null. */
    final String kingdom, tag;
    final Map<String, Double> likes = new HashMap<>();
    final boolean brave; final double skill;
    /** Yapi zevki: ahsap, tas, kale, renkli, dogal, modern. */
    final String taste;
    /** Konusma bicimi. */
    final String style; final List<String> calls; final double chatty;
    final int from, to; // sevdigi saatler
    final UUID id;

    Persona(String line) {
        String[] a = line.split("\\|", -1);
        name = a[0].trim(); circle = a[1].trim();
        String[] k = a[2].trim().split(":"); kingdom = k.length == 2 ? k[0] : null; tag = k.length == 2 ? k[1] : null;
        for (String s : a[3].trim().split("\\s+")) { String[] x = s.split("="); likes.put(x[0], Double.parseDouble(x[1])); }
        taste = a[4].trim();
        String[] c = a[5].trim().split("\\s+"); brave = Double.parseDouble(c[0]) > 0.5; skill = Double.parseDouble(c[1]);
        String[] h = a[6].trim().split("-"); from = Integer.parseInt(h[0]); to = Integer.parseInt(h[1]);
        style = a[7].trim(); chatty = Double.parseDouble(a[8].trim());
        calls = a[9].isBlank() ? List.of() : List.of(a[9].trim().split(";"));
        id = UUID.nameUUIDFromBytes(("PisanBot:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    double like(String k) { return likes.getOrDefault(k, 1.0); }
    boolean king() { return kingdom != null; }
    /** Saatin bu oyuncuya uygunlugu. */
    boolean awake(int hour) { return from <= to ? hour >= from && hour < to : hour >= from || hour < to; }
}
