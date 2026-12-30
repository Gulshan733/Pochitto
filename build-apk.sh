#!/usr/bin/env bash
# Builds the phone app on Linux or WSL (Ubuntu):
#   sudo apt install openjdk-17-jdk-headless aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
set -euo pipefail
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT

# One signing key for every release. Back up signing-key/ and never publish it.
if [ ! -f signing-key/release.keystore ]; then
  mkdir -p signing-key
  head -c 24 /dev/urandom | base64 | tr -d '/+=' > signing-key/password.txt
  keytool -genkeypair -keystore signing-key/release.keystore -storetype PKCS12 -alias pochitto \
    -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Pochitto" \
    -storepass:file signing-key/password.txt -keypass:file signing-key/password.txt
fi

mkdir -p "$OUT/classes" dist
javac -nowarn --release 8 -classpath "$JAR" -d "$OUT/classes" android/src/io/github/gulshan733/pochitto/*.java
dalvik-exchange --dex --output="$OUT/classes.dex" "$OUT/classes"
aapt package -f -M android/AndroidManifest.xml -S android/res -I "$JAR" -F "$OUT/unaligned.apk"
(cd "$OUT" && aapt add unaligned.apk classes.dex >/dev/null)
zipalign -f 4 "$OUT/unaligned.apk" "$OUT/aligned.apk"
apksigner sign --ks signing-key/release.keystore --ks-pass file:signing-key/password.txt \
  --min-sdk-version 21 --out dist/Pochitto.apk "$OUT/aligned.apk"
rm -f dist/Pochitto.apk.idsig
echo "Built dist/Pochitto.apk"
