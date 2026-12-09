#!/bin/sh
# NexusRouter: orijinal jar + yamali BackendAvailability. Kullanim: ./build.sh NexusRouter.jar velocity.jar (veya velocity-api + deps)
set -e
ORIG="$1"; CP="$2"; cd "$(dirname "$0")"
rm -rf build && mkdir -p build/classes
javac --release 21 -proc:none -cp "$CP:$ORIG" -d build/classes $(find src -name '*.java')
cp "$ORIG" build/NexusRouter.jar
(cd build/classes && zip -qr ../NexusRouter.jar .)
echo built build/NexusRouter.jar
