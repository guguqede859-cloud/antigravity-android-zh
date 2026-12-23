#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT_DIR"

# Android SDK toolchain configuration
ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-/opt/android-sdk}"
BUILD_TOOLS_VERSION="${BUILD_TOOLS_VERSION:-35.0.0}"
PLATFORM_API="${PLATFORM_API:-35}"
MIN_SDK="${MIN_SDK:-29}"
TARGET_SDK="${TARGET_SDK:-35}"
VERSION_CODE="${VERSION_CODE:-101}"
VERSION_NAME="${VERSION_NAME:-1.0.1}"

BUILD_TOOLS="${ANDROID_SDK_ROOT}/build-tools/${BUILD_TOOLS_VERSION}"
ANDROID_JAR="${ANDROID_SDK_ROOT}/platforms/android-${PLATFORM_API}/android.jar"

AAPT2="${BUILD_TOOLS}/aapt2"
D8="${BUILD_TOOLS}/d8"
ZIPALIGN="${BUILD_TOOLS}/zipalign"
APKSIGNER="${BUILD_TOOLS}/apksigner"
DEXDUMP="${BUILD_TOOLS}/dexdump"

# Release keystore configuration (persistent across builds)
KEYSTORE_DIR="${ROOT_DIR}/keystore"
KEYSTORE_PATH="${KEYSTORE_PATH:-${KEYSTORE_DIR}/antigravity-zh.jks}"
KEY_ALIAS="${KEY_ALIAS:-antigravity-zh}"
KEYSTORE_PASS="${KEYSTORE_PASS:-antigravity-zh-release}"
KEY_PASS="${KEY_PASS:-${KEYSTORE_PASS}}"

BUILD_DIR="${ROOT_DIR}/build"
DIST_DIR="${ROOT_DIR}/dist"
OUTPUT_APK="${DIST_DIR}/Antigravity-Android-ZH-v${VERSION_NAME}.apk"

log() {
    printf '[build.sh] %s\n' "$*"
}

die() {
    printf '[build.sh] ERROR: %s\n' "$*" >&2
    exit 1
}

# Verify toolchain prerequisites
for tool in "$AAPT2" "$D8" "$ZIPALIGN" "$APKSIGNER" "$DEXDUMP"; do
    [[ -x "$tool" ]] || die "Missing Android build tool: $tool"
done
[[ -f "$ANDROID_JAR" ]] || die "Missing platform android.jar: $ANDROID_JAR"
command -v javac >/dev/null 2>&1 || die "Missing javac on PATH"
command -v keytool >/dev/null 2>&1 || die "Missing keytool on PATH"
command -v zip >/dev/null 2>&1 || die "Missing zip on PATH"

log "Cleaning build directories..."
rm -rf "$BUILD_DIR"
mkdir -p \
    "${BUILD_DIR}/stubs-classes" \
    "${BUILD_DIR}/res-compiled" \
    "${BUILD_DIR}/gen" \
    "${BUILD_DIR}/app-classes" \
    "${BUILD_DIR}/dex" \
    "$DIST_DIR" \
    "$KEYSTORE_DIR"

# Step 1: Compile compile-only Xposed API 82 stubs (NEVER passed to d8!)
STUBS_SOURCES="${BUILD_DIR}/stubs-sources.txt"
if [[ -d "${ROOT_DIR}/xposed-stubs" ]]; then
    find "${ROOT_DIR}/xposed-stubs" -type f -name '*.java' | sort > "$STUBS_SOURCES"
else
    : > "$STUBS_SOURCES"
fi

if [[ -s "$STUBS_SOURCES" ]]; then
    STUBS_COUNT="$(wc -l < "$STUBS_SOURCES")"
    log "Step 1/8: Compiling ${STUBS_COUNT} compile-only Xposed stub source(s)..."
    javac --release 17 -encoding UTF-8 \
        -cp "$ANDROID_JAR" \
        -d "${BUILD_DIR}/stubs-classes" \
        "@${STUBS_SOURCES}"
else
    die "No Java sources found under xposed-stubs/"
fi

# Step 2: Compile & link Android resources + assets with aapt2
log "Step 2/8: Compiling Android resources with aapt2..."
"$AAPT2" compile \
    --dir "${ROOT_DIR}/app/src/main/res" \
    -o "${BUILD_DIR}/res-compiled/res.zip"

AAPT2_LINK_ARGS=(
    -I "$ANDROID_JAR"
    --manifest "${ROOT_DIR}/app/src/main/AndroidManifest.xml"
    --java "${BUILD_DIR}/gen"
    --min-sdk-version "$MIN_SDK"
    --target-sdk-version "$TARGET_SDK"
    --version-code "$VERSION_CODE"
    --version-name "$VERSION_NAME"
    --auto-add-overlay
    -o "${BUILD_DIR}/unsigned-unaligned.apk"
)

if [[ -d "${ROOT_DIR}/app/src/main/assets" ]]; then
    AAPT2_LINK_ARGS+=(-A "${ROOT_DIR}/app/src/main/assets")
fi

AAPT2_LINK_ARGS+=("${BUILD_DIR}/res-compiled/res.zip")

log "Step 3/8: Linking resources, manifest, and assets with aapt2..."
"$AAPT2" link "${AAPT2_LINK_ARGS[@]}"

# Step 4: Compile application Java sources + generated R.java
APP_SOURCES="${BUILD_DIR}/app-sources.txt"
find "${ROOT_DIR}/app/src/main/java" "${BUILD_DIR}/gen" -type f -name '*.java' | sort > "$APP_SOURCES"
[[ -s "$APP_SOURCES" ]] || die "No Java sources found in app/src/main/java"

APP_COUNT="$(wc -l < "$APP_SOURCES")"
log "Step 4/8: Compiling ${APP_COUNT} app Java source(s) (Java 17 bytecode)..."
javac --release 17 -encoding UTF-8 \
    -Xlint:-options \
    -cp "${ANDROID_JAR}:${BUILD_DIR}/stubs-classes" \
    -d "${BUILD_DIR}/app-classes" \
    "@${APP_SOURCES}"

# Step 5: Convert ONLY app-classes to DEX via d8 (never include stubs-classes!)
mapfile -t CLASS_FILES < <(find "${BUILD_DIR}/app-classes" -type f -name '*.class' | sort)
[[ "${#CLASS_FILES[@]}" -gt 0 ]] || die "No compiled .class files found in build/app-classes"

log "Step 5/8: Running d8 on ${#CLASS_FILES[@]} app class file(s)..."
"$D8" \
    --release \
    --min-api "$MIN_SDK" \
    --lib "$ANDROID_JAR" \
    --output "${BUILD_DIR}/dex" \
    "${CLASS_FILES[@]}"

[[ -f "${BUILD_DIR}/dex/classes.dex" ]] || die "d8 did not produce build/dex/classes.dex"

# Guardrail: Verify ZERO de/robv/android/xposed classes are defined in any DEX file
for dex_file in "${BUILD_DIR}/dex"/classes*.dex; do
    if "$DEXDUMP" "$dex_file" | grep -qE "Class descriptor[[:space:]]*:[[:space:]]*'Lde/robv/android/xposed/"; then
        die "CRITICAL: Xposed stub class leaked into ${dex_file}! Refusing to package APK."
    fi
done
log "Verified ZERO de/robv/android/xposed/* class definitions in DEX."

# Step 6: Package classes*.dex into unsigned APK and zipalign
log "Step 6/8: Packaging DEX into APK and running zipalign..."
(
    cd "${BUILD_DIR}/dex"
    zip -q -u "${BUILD_DIR}/unsigned-unaligned.apk" classes*.dex
)

"$ZIPALIGN" -f -p 4 \
    "${BUILD_DIR}/unsigned-unaligned.apk" \
    "${BUILD_DIR}/unsigned-aligned.apk"

# Step 7: Ensure persistent RSA-2048 release keystore exists
if [[ ! -f "$KEYSTORE_PATH" ]]; then
    log "Step 7/8: Generating persistent RSA-2048 release keystore at ${KEYSTORE_PATH}..."
    keytool -genkeypair -noprompt \
        -keystore "$KEYSTORE_PATH" \
        -storetype PKCS12 \
        -alias "$KEY_ALIAS" \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -storepass "$KEYSTORE_PASS" \
        -keypass "$KEY_PASS" \
        -dname "CN=Antigravity Android ZH, OU=Localization, O=Antigravity ZH Community, L=Global, S=Global, C=CN"
else
    log "Step 7/8: Using existing release keystore at ${KEYSTORE_PATH}..."
fi

# Step 8: Sign APK (v1/v2/v3) and verify signature
log "Step 8/8: Signing and verifying APK -> ${OUTPUT_APK}..."
"$APKSIGNER" sign \
    --ks "$KEYSTORE_PATH" \
    --ks-key-alias "$KEY_ALIAS" \
    --ks-pass "pass:${KEYSTORE_PASS}" \
    --key-pass "pass:${KEY_PASS}" \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --out "$OUTPUT_APK" \
    "${BUILD_DIR}/unsigned-aligned.apk"

"$APKSIGNER" verify --verbose --print-certs "$OUTPUT_APK"

APK_SIZE="$(du -h "$OUTPUT_APK" | awk '{print $1}')"
log "BUILD SUCCESSFUL: ${OUTPUT_APK} (${APK_SIZE})"
