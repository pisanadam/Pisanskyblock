#!/bin/bash
# Butun kalite x animasyon paketlerini uretir: packs/PisanStrike-<model>-<fps>.zip ve packs/sha1.txt
# Modeller smooth-src/*.npz ara verisinden puruzsuz, keskin kenarli uretilir (tools/smooth_model.py).
# Animasyon karelerinin ucgen sayisi kare hizina gore secilir: her kare yuklenirken ayri pisirildigi icin
# cok kareli (120 FPS) paketlerde daha az, az kareli (20 FPS) paketlerde daha cok. Toplam, 2GB bellekli
# istemcide paket degistirirken (eski + yeni paket birlikte) yetecek sekilde tutuldu.
cd "$(dirname "$0")/.." || exit 1
mkdir -p out packs; : > out/sha1.txt
declare -A ANIM=(
  [dusuk-20]=700 [dusuk-60]=700 [dusuk-120]=500
  [orta-20]=700  [orta-60]=700  [orta-120]=500
  [yuksek-20]=700 [yuksek-60]=700 [yuksek-120]=500
  [ekstra-20]=700 [ekstra-60]=500 [ekstra-120]=400
  [ultra-20]=700 [ultra-60]=500 [ultra-120]=400
)
for t in dusuk orta yuksek ekstra ultra; do
  [ -d out/smooth-$t/models ] || python3 tools/smooth_model.py build smooth-src out/smooth-$t --tier $t >/dev/null || exit 1
done
for n in $(printf '%s\n' "${ANIM[@]}" | sort -un); do
  [ -d out/smooth-anim$n/models ] || python3 tools/smooth_model.py build smooth-src out/smooth-anim$n --faces $n >/dev/null || exit 1
done
for m in dusuk orta yuksek ekstra ultra; do
  for f in 20 60 120; do
    o=out/PisanStrike-$m-$f.zip; n=${ANIM[$m-$f]}
    PISAN_HQ_DIR=$PWD/out/smooth-$m PISAN_ANIM_LOD_DIR=$PWD/out/smooth-anim$n PISAN_ANIM_FPS=$f python3 build_pack.py $o >/dev/null || exit 1
    echo "$m-$f $(sha1sum $o | cut -c1-40) $(stat -c %s $o)" | tee -a out/sha1.txt
  done
done
cp out/*.zip out/sha1.txt packs/
