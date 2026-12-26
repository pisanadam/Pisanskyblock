#!/usr/bin/env bash
# Tum surumlerin kodunu yamalar ve tek jar yapar. Kullanim: IS=<calisma dizini> bash hepsi.sh <surum>
# Calisma dizini: jars/{1.21.11,26.2,26.3}.jar (yayindaki mod), mc/<surum>.jar (istemciler), f261 ve f264 (acilmis Fabric API),
# lib/tr.jar (tiny-remapper), lib/es.tiny (arac/esleme.py ciktisi), lib/named.jar (1.21.11 Mojang adlariyla), ../cl/cp.txt ve ../tools/derle.sh (26.3 yollari).
set -e; cd "${IS:?}"; unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS; J=/usr/lib/jvm/java-25-openjdk-amd64/bin; P=${P:-/home/user/Pisanskyblock/pisantutus}
bash ../tools/derle.sh; T=$P/target/PisanTutus-1.0.0.jar; L=../cl/libs/org/ow2/asm; ASM=$L/asm/9.10.1/asm-9.10.1.jar:$L/asm-commons/9.10.1/asm-commons-9.10.1.jar:$L/asm-tree/9.10.1/asm-tree-9.10.1.jar
rm -rf arac kod; mkdir -p arac kod; $J/javac -cp $ASM -d arac $P/surumler/arac/Yama.java
$J/java -jar lib/tr.jar $T lib/tutus-inter.jar lib/es.tiny named intermediary lib/named.jar >/dev/null 2>&1 &
for v in 26.1:26.1.2:f261 26.4:26.4.1:f264; do IFS=: read r m f <<< $v
$J/javac --release 25 -proc:none -nowarn -cp "mc/$m.jar:$(ls $f/META-INF/jars/*.jar | paste -sd:):$(cat ../cl/cp.txt)" -d kod/$r $(find $P/surumler/$r -name '*.java') & done; wait
Y="$J/java -cp arac:$ASM Yama"
for v in 26.1:26.2 26.2:26.2 26.3:26.3 26.4:26.3; do IFS=: read r m <<< $v; ($Y $r jars/$m.jar kod/$r; $Y $r $T kod/$r) & done
(mkdir -p kod/1.21.11; cd kod/1.21.11; unzip -qo ../../jars/1.21.11.jar '*.class'; cd ../..; $Y 1.21.11 lib/tutus-inter.jar kod/1.21.11) & wait
python3 -I $P/surumler/paket.py jars/26.3.jar kod jars $P/target/Tactical-Arsenal-$1.jar $1
