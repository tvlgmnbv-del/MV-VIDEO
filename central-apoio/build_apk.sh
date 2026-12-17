#!/bin/bash
# Apoio 3.5.1 — acesso pelo código do FIREBASE. — Android puro, SEM bibliotecas Firebase.
# Fala com o Firebase por HTTPS direto (Auth/Firestore REST).
# Monta sem Gradle: aapt2/javac/d8/zipalign/apksigner.
set -e
if [ -z "${CENTRAL_FIREBASE_API_KEY:-}" ] && [ -f ~/workspace/.secrets/central-firebase-public.env ]; then
  set -a; . ~/workspace/.secrets/central-firebase-public.env; set +a
fi
if [ -z "${APOIO_ACCESS_HASH:-}" ] && [ -f ~/workspace/.secrets/apoio-access.env ]; then
  set -a; . ~/workspace/.secrets/apoio-access.env; set +a
fi
: "${CENTRAL_FIREBASE_API_KEY:?defina CENTRAL_FIREBASE_API_KEY}"
: "${APOIO_ACCESS_HASH:?defina APOIO_ACCESS_HASH (resumo do codigo)}"
: "${APOIO_ACCESS_SALT:?defina APOIO_ACCESS_SALT}"
PROJECT_ID="${CENTRAL_FIREBASE_PROJECT_ID:-mv-video-d3ed0}"
ROOT=~/workspace/central-build
SRC=~/workspace/apoio351-src
SDK=$ROOT/android-sdk
BT=$SDK/build-tools/35.0.0
ANDROID_JAR=$SDK/platforms/android-35/android.jar
WORK=$SRC/build
rm -rf "$WORK"; mkdir -p "$WORK"/{gen,classes,dex,compiled}
mkdir -p ~/workspace/your_files

# 1) Recursos + link (versão 13 / 3.4.1).
"$BT/aapt2" compile --dir "$SRC/src/main/res" -o "$WORK/compiled/res.zip"
sed 's|<manifest |<manifest package="com.vialaxia.apoio" |' \
  "$SRC/src/main/AndroidManifest.xml" > "$WORK/AndroidManifest.xml"
"$BT/aapt2" link -I "$ANDROID_JAR" --manifest "$WORK/AndroidManifest.xml" \
  -R "$WORK/compiled/res.zip" --auto-add-overlay \
  --java "$WORK/gen" --min-sdk-version 24 --target-sdk-version 35 \
  --version-code 15 --version-name 3.5.1 -o "$WORK/unsigned.apk"

# 2) BuildConfig: configuração pública do projeto (chave de API pública do
# Firebase, igual à que vai em qualquer app cliente). Sem segredos.
mkdir -p "$WORK/gen/com/vialaxia/apoio"
cat > "$WORK/gen/com/vialaxia/apoio/BuildConfig.java" << EOF
package com.vialaxia.apoio;
public final class BuildConfig {
  public static final String APPLICATION_ID = "com.vialaxia.apoio";
  public static final int VERSION_CODE = 15;
  public static final String VERSION_NAME = "3.5.1";
  public static final String FIREBASE_API_KEY = "$CENTRAL_FIREBASE_API_KEY";
  public static final String FIREBASE_PROJECT_ID = "$PROJECT_ID";
  // Resumo seguro do código de acesso do FIREBASE (o mesmo de
  // config/apoioAccess no Firestore). O código puro não vai no APK.
  public static final String APOIO_ACCESS_SALT = "$APOIO_ACCESS_SALT";
  public static final String APOIO_ACCESS_HASH = "$APOIO_ACCESS_HASH";
}
EOF

# 3) javac só com android.jar (zero bibliotecas).
find "$SRC/src/main/java" -name "*.java" > "$WORK/sources.txt"
find "$WORK/gen" -name "*.java" >> "$WORK/sources.txt"
javac -encoding UTF-8 -source 17 -target 17 -cp "$ANDROID_JAR" \
  -d "$WORK/classes" @ "$WORK/sources.txt" 2>/dev/null || \
javac -encoding UTF-8 -source 17 -target 17 -cp "$ANDROID_JAR" \
  -d "$WORK/classes" @"$WORK/sources.txt"

# 4) d8 -> um dex só, leve.
cd "$WORK/classes" && jar --create --file "$WORK/app.jar" . && cd "$WORK"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 24 \
  --lib "$ANDROID_JAR" --output "$WORK/dex" "$WORK/app.jar"
ls -lh "$WORK/dex"

# 5) Dex no APK, alinhar, assinar com a mesma chave das versões anteriores.
python3 - "$WORK/unsigned.apk" "$WORK/dex" << 'PY'
import sys, zipfile, os, glob
apk, dexdir = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, "a", zipfile.ZIP_DEFLATED) as z:
    for d in sorted(glob.glob(os.path.join(dexdir, "classes*.dex"))):
        z.write(d, os.path.basename(d)); print("dex:", os.path.basename(d))
PY
"$BT/zipalign" -f 4 "$WORK/unsigned.apk" "$WORK/apoio-aligned.apk"
"$BT/apksigner" sign --ks "$ROOT/debug.keystore" --ks-pass pass:android \
  --key-pass pass:android --out ~/workspace/your_files/apoio.apk \
  "$WORK/apoio-aligned.apk"
"$BT/apksigner" verify --verbose ~/workspace/your_files/apoio.apk
"$BT/aapt2" dump badging ~/workspace/your_files/apoio.apk | head -8
ls -lh ~/workspace/your_files/apoio.apk
sha256sum ~/workspace/your_files/apoio.apk
echo BUILD_OK
