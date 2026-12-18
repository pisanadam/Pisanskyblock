# Skor tablosu adres yaması (NexusPvP modern + legacy)

Skor tablolarının en altına `pisangames.exaroton.me` satırını ekler (en fazla 15 satır).
Canlı jar'lara ASM ile uygulandı (2026-12-18). Yamalanan jar'lar artık canlıdaki taban jar olduğu için
`build.sh` / `build-legacy.sh` canlı jar'ı taban aldığında yama korunur.

- `PisanFooter.java`: `PisanFooter.add(List<String>)` yardımcı sınıfı (`--release 8` ile derlenir, iki jar'a da eklenir).
- `Patch.java`: `NexusPlugin.board(Player)` içinde satırların 40 karaktere kısaltıldığı döngüden hemen önce `PisanFooter.add(lines)` çağrısı ekler.
- `Patch2.java`:
  - `ret` kipi: legacy `Arcade$Game.lines()` dönüşünden önce ekler.
  - `beforeNew` kipi: modern `ArcadeGame.refreshBoard()` içinde ilk `LinkedHashSet` oluşturulmadan önce ekler.

Derleme: Paper'ın `libraries/org/ow2/asm` altındaki asm ve asm-tree 9.11.1 jar'ları sınıf yoluna konur.
