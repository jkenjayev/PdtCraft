#!/bin/sh
# Builds libpdfcraft_android.so for the Android ABIs and regenerates the Kotlin bindings.
# Needs: rustup targets aarch64-linux-android and x86_64-linux-android, and an Android NDK.
set -eu

HERE="$(cd "$(dirname "$0")" && pwd)"
APP="$HERE/../app"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
NDK="${ANDROID_NDK_HOME:-$(ls -d "$SDK"/ndk/* | sort -V | tail -1)}"
HOST_TAG="$(ls "$NDK/toolchains/llvm/prebuilt" | head -1)"
BIN="$NDK/toolchains/llvm/prebuilt/$HOST_TAG/bin"
API=26
PROFILE="${PROFILE:-release}"

build() { # <rust target> <android abi>
    target="$1"; abi="$2"
    upper="$(echo "$target" | tr 'a-z-' 'A-Z_')"
    under="$(echo "$target" | tr '-' '_')"
    env "CARGO_TARGET_${upper}_LINKER=$BIN/${target}${API}-clang" \
        "CC_${under}=$BIN/${target}${API}-clang" \
        "AR_${under}=$BIN/llvm-ar" \
        "CARGO_TARGET_${upper}_RUSTFLAGS=-C link-arg=-Wl,-z,max-page-size=16384" \
        cargo build --manifest-path "$HERE/Cargo.toml" --target "$target" --profile "$PROFILE" --lib
    out="$HERE/target/$target/$PROFILE/libpdfcraft_android.so"
    mkdir -p "$APP/src/main/jniLibs/$abi"
    cp "$out" "$APP/src/main/jniLibs/$abi/"
}

build aarch64-linux-android arm64-v8a
build x86_64-linux-android x86_64

# The Android libraries are stripped, which removes the metadata the generator reads, so the
# bindings are generated from an unstripped build for this machine.
cargo build --manifest-path "$HERE/Cargo.toml" --lib
HOST_LIB="$(ls "$HERE"/target/debug/libpdfcraft_android.dylib "$HERE"/target/debug/libpdfcraft_android.so 2>/dev/null | head -1)"
# The generator looks for Cargo.toml from the folder it runs in.
cd "$HERE"
cargo run --manifest-path "$HERE/Cargo.toml" --features bindgen --bin uniffi-bindgen -- \
    generate --library "$HOST_LIB" --language kotlin --no-format --out-dir "$APP/src/main/java"
