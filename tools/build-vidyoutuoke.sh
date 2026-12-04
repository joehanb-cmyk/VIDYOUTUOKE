#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"

SDK_ROOT="${ANDROID_SDK_ROOT:-$HOME/S20-APK-Studio/sdk}"
KEYSTORE="${VIDYOUTUOKE_KEYSTORE:-$HOME/S20-APK-Studio/tools/keystore/s20studio.jks}"
ALIAS="${VIDYOUTUOKE_KEY_ALIAS:-s20studio}"

BUILD="$ROOT/build"
OUTPUT="$ROOT/output"
NAME="VIDYOUTUOKE"

for tool in javac d8 aapt2 zipalign apksigner zip find; do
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

echo "[1/7] Cleaning build directories..."
rm -rf "$BUILD/classes" "$BUILD/dex" "$BUILD/resources.zip"
mkdir -p "$BUILD/classes" "$BUILD/dex"

echo "[2/7] Compiling Java..."
mapfile -d '' SOURCES < <(find "$ROOT/src" -name '*.java' -print0)

if [[ ${#SOURCES[@]} -eq 0 ]]; then
    echo "ERROR: No Java source files found"
    exit 1
fi

javac --release 8 -Xlint:-options -classpath "$ANDROID_JAR" -d "$BUILD/classes" "${SOURCES[@]}"

echo "[3/7] Converting to DEX..."
mapfile -d '' CLASSES < <(find "$BUILD/classes" -name '*.class' -print0)

d8 --min-api 23 --lib "$ANDROID_JAR" --output "$BUILD/dex" "${CLASSES[@]}"

echo "[4/7] Packaging APK..."
UNSIGNED="$BUILD/$NAME-unsigned.apk"
ALIGNED="$BUILD/$NAME-aligned.apk"
FINAL="$OUTPUT/$NAME.apk"

rm -f "$UNSIGNED" "$ALIGNED" "$FINAL"

if [[ -d "$ROOT/res" ]]; then
    aapt2 compile --dir "$ROOT/res" -o "$BUILD/resources.zip"
    aapt2 link -I "$ANDROID_JAR" --manifest "$ROOT/AndroidManifest.xml" --min-sdk-version 23 --target-sdk-version 28 --version-code 1 --version-name 1.0 -R "$BUILD/resources.zip" -o "$UNSIGNED"
else
    aapt2 link -I "$ANDROID_JAR" --manifest "$ROOT/AndroidManifest.xml" --min-sdk-version 23 --target-sdk-version 28 --version-code 1 --version-name 1.0 -o "$UNSIGNED"
fi

(cd "$BUILD/dex" && zip -q "$UNSIGNED" classes.dex)

echo "[4.1/7] Packaging DJ sound assets..."
SOUND_DIR="$ROOT/assets/dj-sounds"
REQUIRED_SOUNDS=(
    "applause.wav"
    "chant.mp3"
    "aw-yeah.wav"
    "airhorn.wav"
    "reaction.wav"
    "dj-scratch.wav"
)

if [[ ! -d "$SOUND_DIR" ]]; then
    echo "ERROR: DJ soundpack folder not found: $SOUND_DIR"
    exit 1
fi

for sound in "${REQUIRED_SOUNDS[@]}"; do
    if [[ ! -s "$SOUND_DIR/$sound" ]]; then
        echo "ERROR: Missing DJ sound asset: $SOUND_DIR/$sound"
        exit 1
    fi
done

rm -rf "$BUILD/apk-assets"
mkdir -p "$BUILD/apk-assets/dj-sounds"
for sound in "${REQUIRED_SOUNDS[@]}"; do
    cp "$SOUND_DIR/$sound" "$BUILD/apk-assets/dj-sounds/"
done
(cd "$BUILD/apk-assets" && zip -qr "$UNSIGNED" dj-sounds)

echo "[5/7] Aligning APK..."
zipalign -f 4 "$UNSIGNED" "$ALIGNED"
zipalign -c 4 "$ALIGNED"

echo "[6/7] Signing APK..."
apksigner sign --ks "$KEYSTORE" --ks-key-alias "$ALIAS" --out "$FINAL" "$ALIGNED"

echo "[7/7] Verifying APK..."
apksigner verify --verbose "$FINAL"

echo "BUILD SUCCESSFUL: $FINAL"
ls -lh "$FINAL"
