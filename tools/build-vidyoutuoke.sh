#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"

SDK_ROOT="${ANDROID_SDK_ROOT:-$HOME/S20-APK-Studio/sdk}"
KEYSTORE="${VIDYOUTUOKE_KEYSTORE:-$HOME/S20-APK-Studio/tools/keystore/s20studio.jks}"
ALIAS="${VIDYOUTUOKE_KEY_ALIAS:-s20studio}"

BUILD="$ROOT/build"
OUTPUT="$ROOT/output"
NAME="VIDYOUTUOKE"

for tool in javac d8 aapt2 zipalign apksigner zip find curl; do
    command -v "$tool" >/dev/null 2>&1 || {
        echo "ERROR: Missing build tool: $tool"
        exit 1
    }
done

ANDROID_JAR="$(find "$SDK_ROOT" -type f -name android.jar | sort | tail -n 1)"

if [[ -z "$ANDROID_JAR" ]]; then
    echo "ERROR: android.jar not found under $SDK_ROOT"
    exit 1
fi

if [[ ! -f "$KEYSTORE" ]]; then
    echo "ERROR: Signing keystore not found: $KEYSTORE"
    exit 1
fi

mkdir -p "$BUILD/classes" "$BUILD/dex" "$OUTPUT"

echo "[1/8] Cleaning build directories..."
rm -rf "$BUILD/classes" "$BUILD/dex"
mkdir -p "$BUILD/classes" "$BUILD/dex"

echo "[2/8] Preparing ZXing QR encoder..."
DEPS="$BUILD/deps"
mkdir -p "$DEPS"
ZXING_JAR="$DEPS/core-3.5.3.jar"
if [[ ! -s "$ZXING_JAR" ]]; then
    curl -L --fail --silent --show-error \
        "https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar" \
        -o "$ZXING_JAR"
fi

echo "[3/8] Compiling Java..."
mapfile -d '' SOURCES < <(find "$ROOT/src" -name '*.java' -print0)

if [[ ${#SOURCES[@]} -eq 0 ]]; then
    echo "ERROR: No Java source files found"
    exit 1
fi

javac --release 8 -Xlint:-options -classpath "$ANDROID_JAR:$ZXING_JAR" -d "$BUILD/classes" "${SOURCES[@]}"

echo "[4/8] Converting to DEX..."
mapfile -d '' CLASSES < <(find "$BUILD/classes" -name '*.class' -print0)

d8 --min-api 23 --lib "$ANDROID_JAR" --output "$BUILD/dex" "$ZXING_JAR" "${CLASSES[@]}"

echo "[5/8] Packaging APK..."
UNSIGNED="$BUILD/$NAME-unsigned.apk"
ALIGNED="$BUILD/$NAME-aligned.apk"
FINAL="$OUTPUT/$NAME.apk"

rm -f "$UNSIGNED" "$ALIGNED" "$FINAL"

aapt2 link -I "$ANDROID_JAR" --manifest "$ROOT/AndroidManifest.xml" --min-sdk-version 23 --target-sdk-version 28 --version-code 1 --version-name 1.0 -o "$UNSIGNED"

(cd "$BUILD/dex" && zip -q "$UNSIGNED" classes.dex)

echo "[6/8] Aligning APK..."
zipalign -f 4 "$UNSIGNED" "$ALIGNED"
zipalign -c 4 "$ALIGNED"

echo "[7/8] Signing APK..."
apksigner sign --ks "$KEYSTORE" --ks-key-alias "$ALIAS" --out "$FINAL" "$ALIGNED"

echo "[8/8] Verifying APK..."
apksigner verify --verbose "$FINAL"

echo "BUILD SUCCESSFUL: $FINAL"
ls -lh "$FINAL"
