#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?Set ANDROID_JAR to the Android 35 android.jar}"
: "${ANDROID_BUILD_TOOLS:?Set ANDROID_BUILD_TOOLS to the Android 35 build-tools directory}"
: "${ECJ_JAR:?Set ECJ_JAR to the Eclipse compiler jar (3.39+)}"
: "${FITLINE_KEYSTORE:?Set FITLINE_KEYSTORE to your signing key store}"
: "${FITLINE_KEY_ALIAS:?Set FITLINE_KEY_ALIAS to your key alias}"
: "${FITLINE_KEYSTORE_PASSWORD:?Set FITLINE_KEYSTORE_PASSWORD to your key store password}"
OUT="${FITLINE_OUT:-$PWD/build-local}"
mkdir -p "$OUT"/{classes,gen,dex}
BT=$ANDROID_BUILD_TOOLS
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$BT/aapt2" link -I "$ANDROID_JAR" --manifest app/src/main/AndroidManifest.xml --java "$OUT/gen" --min-sdk-version 26 --target-sdk-version 35 --version-code 1 --version-name 1.0.0 -o "$OUT/resources.apk" "$OUT/res.zip"
mapfile -d '' files < <(find app/src/main/java "$OUT/gen" -name '*.java' -print0)
java -jar "$ECJ_JAR" -proc:none -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR:$BT/core-lambda-stubs.jar" -d "$OUT/classes" "${files[@]}"
jarpath="$OUT/compiled.jar"
(cd "$OUT/classes" && zip -q -r "$jarpath" .)
"$BT/d8" --min-api 26 --lib "$ANDROID_JAR" --output "$OUT/dex" "$jarpath"
cp "$OUT/resources.apk" "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q -0 "$OUT/unsigned.apk" classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks "$FITLINE_KEYSTORE" --ks-key-alias "$FITLINE_KEY_ALIAS" --ks-pass env:FITLINE_KEYSTORE_PASSWORD --out "$OUT/Fitline-1.0.0.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT/Fitline-1.0.0.apk"
"$BT/zipalign" -c -p 4 "$OUT/Fitline-1.0.0.apk"
