#!/bin/bash
# Butun kalite x animasyon paketlerini uretir: packs/PisanStrike-<model>-<fps>.zip ve packs/sha1.txt
# Modeller smooth-src/*.npz ara verisinden puruzsuz (pikselsiz) uretilir (tools/smooth_model.py).
cd "$(dirname "$0")/.." || exit 1
mkdir -p out packs; : > out/sha1.txt
for t in anim dusuk orta yuksek ekstra ultra; do
  [ -d out/smooth-$t/models ] || python3 tools/smooth_model.py build smooth-src out/smooth-$t --tier $t >/dev/null || exit 1
done
for m in dusuk orta yuksek ekstra ultra; do
  for f in 20 60 120; do
    o=out/PisanStrike-$m-$f.zip
    PISAN_HQ_DIR=$PWD/out/smooth-$m PISAN_ANIM_LOD_DIR=$PWD/out/smooth-anim PISAN_ANIM_FPS=$f python3 build_pack.py $o >/dev/null || exit 1
    echo "$m-$f $(sha1sum $o | cut -c1-40) $(stat -c %s $o)" | tee -a out/sha1.txt
  done
done
cp out/*.zip out/sha1.txt packs/
