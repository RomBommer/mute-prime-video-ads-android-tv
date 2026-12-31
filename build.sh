#!/bin/bash
# Tests, then builds prime-ad-dimmer.apk. Needs: aapt apksigner dalvik-exchange libandroid-23-java zipalign
set -euo pipefail; cd "$(dirname "$0")"; J=/usr/lib/android-sdk/platforms/android-23/android.jar; rm -rf out; bash test.sh; mkdir -p out/c
javac --release 8 -nowarn -Xlint:-options -cp "$J" -d out/c src/local/tv/addimmer/*.java
if javap -c -p -cp out/c $(cd out/c && find . -name '*.class' | sed 's#^\./##; s#\.class$##; s#/#.#g') 2>/dev/null | grep -q invokedynamic; then echo 'STOP: lambda found; this build tool cannot convert it and the app would crash on the TV'; exit 1; fi
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/c
aapt package -f -M AndroidManifest.xml -S res -I "$J" -F out/u.apk; (cd out && aapt add u.apk classes.dex >/dev/null); zipalign -f 4 out/u.apk out/a.apk
if [ ! -f key.jks ]; then (umask 077; head -c 24 /dev/urandom | base64 | tr -d '/+=\n' > key.pass; keytool -genkeypair -keystore key.jks -storepass:file key.pass -alias k -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=local" 2>/dev/null); fi
apksigner sign --ks key.jks --ks-pass file:key.pass --min-sdk-version 26 --out prime-ad-dimmer.apk out/a.apk; apksigner verify --min-sdk-version 26 prime-ad-dimmer.apk; ls -l prime-ad-dimmer.apk
