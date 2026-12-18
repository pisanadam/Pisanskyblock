package dev.nexuspvp;

import java.util.List;

/** Pisan: her skor tablosunun en altina sunucu adresini yazar (en fazla 15 satir). */
public final class PisanFooter {
   public static final String LINE = "\u00a7episangames.exaroton.me";

   private PisanFooter() {
   }

   public static void add(List<String> lines) {
      if (lines.contains(LINE)) {
         return;
      }
      while (lines.size() >= 15) {
         lines.remove(lines.size() - 1);
      }
      lines.add(LINE);
   }
}
