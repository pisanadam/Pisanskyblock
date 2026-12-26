#!/usr/bin/env bash
# Kullanim: CP=<26.3 istemci jar'i + kutuphaneler> TA=<Tactical Arsenal 2.2.0 jar'i> bash build.sh
set -e; cd "$(dirname "$0")"; : "${CP:?}" "${TA:?}"; J=${JAVA_HOME:+$JAVA_HOME/bin/}
rm -rf target; mkdir -p target/classes; cp -r src/main/resources/. target/classes/
"${J}javac" --release 25 -proc:none -nowarn -cp "$CP:$TA" -d target/classes $(find src/main/java -name '*.java')
"${J}jar" cf target/PisanTutus-1.0.0.jar -C target/classes .
