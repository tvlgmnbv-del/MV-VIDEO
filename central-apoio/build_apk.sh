#!/bin/bash
# Monta o APK da central sem Gradle (o cliente HTTP do Gradle é bloqueado
# pelo proxy; curl funciona). Usa aapt2/javac/d8/zipalign/apksigner.
set -e
if [ -z "${CENTRAL_FIREBASE_API_KEY:-}" ] && [ -f ~/workspace/.secrets/central-firebase-public.env ]; then set -a; . ~/workspace/.secrets/central-firebase-public.env; set +a; fi
mkdir -p ~/workspace/your_files
export FIREBASE_API_KEY="${FIREBASE_API_KEY:-${CENTRAL_FIREBASE_API_KEY:-}}"
export FIREBASE_APP_ID="${FIREBASE_APP_ID:-${CENTRAL_FIREBASE_APP_ID:-}}"
export FIREBASE_PROJECT_ID="${FIREBASE_PROJECT_ID:-${CENTRAL_FIREBASE_PROJECT_ID:-mv-video-d3ed0}}"
ROOT=~/workspace/central-build
SRC=~/workspace/apoio
SDK=$ROOT/android-sdk
BT=$SDK/build-tools/35.0.0
ANDROID_JAR=$SDK/platforms/android-35/android.jar
LIBS=$ROOT/deps/libs
WORK=~/workspace/apoio/build
rm -rf "$WORK"; mkdir -p "$WORK"/{gen,classes,dex,aar-res,compiled}
cd "$WORK"

# 1) Escolher 1 versão por artefato (mapa explícito, senão a maior).
python3 - "$LIBS" "$WORK/build-libs" << 'PY'
import os, re, sys, shutil
src, dst = sys.argv[1], sys.argv[2]
os.makedirs(dst, exist_ok=True)
PREFER = {
 "firebase-common":"21.0.0","firebase-components":"18.0.0","firebase-auth-interop":"20.0.0",
 "firebase-installations":"18.0.0","firebase-installations-interop":"18.0.0",
 "play-services-basement":"18.4.0","play-services-tasks":"18.2.0","play-services-base":"18.0.1",
 "play-services-auth-api-phone":"18.0.2","annotation":"1.5.0","core":"1.13.1",
 "lifecycle-runtime":"2.6.2","kotlin-stdlib":"1.8.22","kotlin-stdlib-common":"1.8.22",
 "kotlin-stdlib-jdk8":"1.8.22","kotlinx-coroutines-core":"1.7.3","kotlinx-coroutines-core-jvm":"1.7.3",
 "kotlinx-coroutines-play-services":"1.7.3","kotlinx-coroutines-android":"1.7.3",
 "protobuf-javalite":"3.25.1","transport-backend-cct":"3.1.9","transport-runtime":"3.1.9",
 "transport-api":"3.1.0","firebase-encoders-json":"18.0.0","firebase-datatransport":"18.2.0",
 "firebase-database-collection":"18.0.1","protolite-well-known-types":"18.0.0",
 "firebase-annotations":"16.2.0","collection":"1.1.0","concurrent-futures":"1.1.0",
 "error_prone_annotations":"2.26.0","fragment":"1.1.0","versionedparcelable":"1.1.1",
 "savedstate":"1.0.0","lifecycle-viewmodel":"2.1.0","core-common":"2.2.0",
 "play-services-cloud-messaging":"17.2.0","play-services-stats":"17.0.2",
 "credentials":"1.2.0-rc01","credentials-play-services-auth":"1.2.0-rc01",
 "play-services-auth":"20.7.0","play-services-auth-base":"18.0.4","recaptcha":"18.5.1",
 "integrity":"1.3.0","googleid":"1.1.0","browser":"1.4.0","activity":"1.0.0",
 "customview":"1.0.0","interpolator":"1.0.0","localbroadcastmanager":"1.0.0",
 "loader":"1.0.0","viewpager":"1.0.0","legacy-support-core-utils":"1.0.0",
 "lifecycle-livedata":"2.0.0","core-runtime":"2.2.0","startup-runtime":"1.1.1",
 "profileinstaller":"1.3.0","annotation-experimental":"1.4.0",
 "play-services-measurement-base":"22.1.2","play-services-measurement-api":"22.1.2",
 "play-services-fido":"20.1.0","firebase-measurement-connector":"19.0.0",
 "firebase-appcheck-interop":"17.0.0","firebase-iid-interop":"17.1.0",
 "firebase-encoders-proto":"16.0.0","firebase-encoders":"17.0.0",
 "grpc-android":"1.62.2","grpc-api":"1.62.2","grpc-core":"1.62.2","grpc-okhttp":"1.62.2",
 "grpc-protobuf-lite":"1.62.2","grpc-protobuf":"1.62.2","grpc-stub":"1.62.2","grpc-util":"1.62.2",
 "guava":"32.1.3-android","okhttp":"4.12.0","okio":"3.4.0","protobuf-java":"3.25.1",
 "opencensus-api":"0.31.1","opencensus-contrib-grpc-metrics":"0.31.1",
 "perfmark-api":"0.26.0","animal-sniffer-annotations":"1.24","checker-qual":"3.42.0",
 "j2objc-annotations":"3.0.0","failureaccess":"1.0.2","jsr305":"3.0.2",
 "annotations":"13.0","listenablefuture":"1.0",
}
def verkey(v):
    parts = re.split(r"[.\-]", v)
    out = []
    for p in parts:
        out.append((0, int(p), "") if p.isdigit() else (1, 0, p))
    return out
groups = {}
for f in os.listdir(src):
    m = re.match(r"(.+)-(\d[\d.\w\-]*)\.(aar|jar)$", f)
    if not m: continue
    name, ver, ext = m.groups()
    if name == "listenablefuture" and ver.startswith("9999"): continue
    groups.setdefault(name, []).append((ver, ext, f))
chosen = []
for name, items in sorted(groups.items()):
    want = PREFER.get(name)
    pick = None
    if want:
        for ver, ext, f in items:
            if ver == want: pick = (ver, ext, f); break
    if not pick:
        pick = max(items, key=lambda t: verkey(t[0]))
    ver, ext, f = pick
    dest = os.path.join(dst, f)
    shutil.copy(os.path.join(src, f), dest)
    chosen.append(dest)
    print("usar:", f)
print("total:", len(chosen))
PY

# 2) Extrair classes.jar dos AARs e recursos dos AARs.
mkdir -p "$WORK/build-libs-classes"
for a in "$WORK"/build-libs/*.aar; do
  base=$(basename "$a" .aar)
  mkdir -p "$WORK/aar-tmp/$base"
  unzip -o -q "$a" classes.jar -d "$WORK/aar-tmp/$base" 2>/dev/null || true
  [ -f "$WORK/aar-tmp/$base/classes.jar" ] && cp "$WORK/aar-tmp/$base/classes.jar" "$WORK/build-libs-classes/$base.jar"
  if unzip -l "$a" | grep -q " res/"; then
    mkdir -p "$WORK/aar-res/$base"
    unzip -o -q "$a" "res/*" "AndroidManifest.xml" -d "$WORK/aar-res/$base" 2>/dev/null || true
  fi
done
cp "$WORK"/build-libs/*.jar "$WORK/build-libs-classes/" 2>/dev/null || true
ls "$WORK/build-libs-classes" | wc -l

# 3) Compilar recursos (central + AARs).
"$BT/aapt2" compile --dir "$SRC/src/main/res" -o "$WORK/compiled/apoio.zip"
for d in "$WORK"/aar-res/*/; do
  [ -d "$d/res" ] && "$BT/aapt2" compile --dir "$d/res" -o "$WORK/compiled/$(basename $d).zip" 2>/dev/null || true
done

# 4) Linkar (gera APK sem dex + R.java). O aapt2 exige 'package' no
# manifest; o AGP injeta isso do namespace, aqui usamos uma cópia.
sed 's|<manifest |<manifest package="com.vialaxia.apoio" |' "$SRC/src/main/AndroidManifest.xml" > "$WORK/AndroidManifest.xml"
"$BT/aapt2" link -I "$ANDROID_JAR" --manifest "$WORK/AndroidManifest.xml" \
  -R "$WORK"/compiled/*.zip --auto-add-overlay \
  --java "$WORK/gen" --min-sdk-version 24 --target-sdk-version 35 \
  --version-code 2 --version-name 1.1.0 -o "$WORK/unsigned.apk"

# 5) BuildConfig.java. A configuração pública do app Firebase da central
# vem de variáveis de ambiente na hora de compilar (igual ao
# build.gradle.kts) e fica embutida no APK, como no Via Láxia.
mkdir -p "$WORK/gen/com/vialaxia/central"
cat > "$WORK/gen/com/vialaxia/central/BuildConfig.java" << EOF
package com.vialaxia.apoio;
public final class BuildConfig {
  public static final boolean DEBUG = true;
  public static final String APPLICATION_ID = "com.vialaxia.apoio";
  public static final String BUILD_TYPE = "debug";
  public static final int VERSION_CODE = 2;
  public static final String VERSION_NAME = "1.1.0";
  public static final String FIREBASE_API_KEY = "${FIREBASE_API_KEY:-}";
  public static final String FIREBASE_APP_ID = "${FIREBASE_APP_ID:-}";
  public static final String FIREBASE_PROJECT_ID = "${FIREBASE_PROJECT_ID:-mv-video-d3ed0}";
}
EOF
grep -q 'FIREBASE_API_KEY = "AIza' "$WORK/gen/com/vialaxia/central/BuildConfig.java" || { echo "ERRO: FIREBASE_API_KEY nao definida"; exit 1; }
grep -q 'FIREBASE_APP_ID = "1:' "$WORK/gen/com/vialaxia/central/BuildConfig.java" || { echo "ERRO: FIREBASE_APP_ID nao definida"; exit 1; }
echo "BuildConfig: Firebase da central configurado (valores nao mostrados)"

# 6) javac.
CP="$ANDROID_JAR:$(ls "$WORK"/build-libs-classes/*.jar | tr '\n' ':')"
find "$SRC/src/main/java" -name "*.java" > "$WORK/sources.txt"
find "$WORK/gen" -name "*.java" >> "$WORK/sources.txt"
javac -encoding UTF-8 -source 17 -target 17 -cp "$CP" -d "$WORK/classes" @"$WORK/sources.txt"

# 7) d8 -> dex (d8 não aceita diretório aqui: empacota as classes em jar).
cd "$WORK/classes" && jar --create --file "$WORK/app.jar" . && cd "$WORK"
# guava já traz ListenableFuture; o jar avulso duplicaria a classe no d8.
rm -f "$WORK/build-libs-classes/listenablefuture-1.0.jar"
# protobuf-javalite já traz as classes do protobuf; o protobuf-java duplicaria.
rm -f "$WORK/build-libs-classes/protobuf-java-3.25.1.jar"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 24 \
  --lib "$ANDROID_JAR" --output "$WORK/dex" "$WORK/app.jar" "$WORK"/build-libs-classes/*.jar

ls -lh "$WORK/dex"
# 8) Colocar os dex no APK, alinhar e assinar.
python3 - "$WORK/unsigned.apk" "$WORK/dex" << 'PY'
import sys, zipfile, os, glob
apk, dexdir = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, "a", zipfile.ZIP_DEFLATED) as z:
    for d in sorted(glob.glob(os.path.join(dexdir, "classes*.dex"))):
        z.write(d, os.path.basename(d))
        print("dex adicionado:", os.path.basename(d))
PY
"$BT/zipalign" -f 4 "$WORK/unsigned.apk" "$WORK/apoio-aligned.apk"
if [ ! -f "$ROOT/debug.keystore" ]; then
  keytool -genkeypair -keystore "$ROOT/debug.keystore" -storepass android -alias androiddebugkey -keypass android -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -keysize 2048 -validity 10000
fi
"$BT/apksigner" sign --ks "$ROOT/debug.keystore" --ks-pass pass:android --key-pass pass:android --out ~/workspace/your_files/apoio.apk "$WORK/apoio-aligned.apk"
"$BT/apksigner" verify --verbose ~/workspace/your_files/apoio.apk
"$BT/aapt2" dump badging ~/workspace/your_files/apoio.apk | head -8
ls -lh ~/workspace/your_files/apoio.apk; sha256sum ~/workspace/your_files/apoio.apk
echo BUILD_OK
