#!/bin/bash
# Butun kalite x animasyon paketlerini uretir: out/PisanStrike-<model>-<fps>.zip ve out/sha1.txt
cd "$(dirname "$0")/.." || exit 1
mkdir -p out packs; : > out/sha1.txt
for m in dusuk orta yuksek ekstra ultra; do
  d=countercraft-hq; [ $m != dusuk ] && d=countercraft-hq-$m
  for f in 20 60 120; do
    o=out/PisanStrike-$m-$f.zip
    PISAN_HQ_DIR=$PWD/$d PISAN_ANIM_FPS=$f python3 build_pack.py $o >/dev/null || exit 1
    echo "$m-$f $(sha1sum $o | cut -c1-40) $(stat -c %s $o)" | tee -a out/sha1.txt
  done
done
cp out/*.zip out/sha1.txt packs/
