#!/bin/bash
# Runs the logic tests. build.sh refuses to build if this fails.
set -e; cd "$(dirname "$0")"; mkdir -p out/t; javac --release 8 -nowarn -d out/t src/local/tv/addimmer/Core.java src/local/tv/addimmer/Vol.java src/local/tv/addimmer/Pairing.java test/CoreTest.java test/CoreTestF.java 2>&1 | grep -v "^warning\|^[0-9]* warning" || true
java -cp out/t CoreTest
java -cp out/t CoreTestF
