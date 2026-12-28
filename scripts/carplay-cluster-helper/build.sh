#!/bin/sh
# Builds the two libraries Impulse ships in assets/carplay_cluster and records what they were built from.
# Usage: NDK=<ndk dir> sh build.sh   (any NDK 27 host; paths are relative to this script)
set -e
cd "$(dirname "$0")"
CLANG=$(ls "$NDK"/toolchains/llvm/prebuilt/*/bin/clang* | grep -E '/clang(\.exe)?$' | head -1)
OUT=../../app/src/main/assets/carplay_cluster
TMP=build-tmp; mkdir -p "$TMP" "$OUT"
cc() { "$CLANG" --target=aarch64-linux-android28 -O2 -Wall -Wextra -shared -fPIC -fvisibility=hidden \
  -Wl,-z,max-page-size=4096 -Wl,--build-id=sha1 -Wl,-s "$@"; }
cc impulse_cp_cluster.c -o "$TMP/helper" -llog -ldl
echo 'int impulse_cp_stub;' > "$TMP/stub.c"
cc -nostdlib -Wl,-soname,libcarplay_jni_oem.so "$TMP/stub.c" -o "$TMP/libcarplay_jni_oem.so"
cc -Wl,-soname,libimpulse_cp_shim.so impulse_cp_shim.c -o "$TMP/shim" -Wl,--no-as-needed "$TMP/libcarplay_jni_oem.so" \
  -Wl,--as-needed -llog -ldl
cp "$TMP/helper" "$OUT/libimpulse_cp_cluster.so"
cp "$TMP/shim" "$OUT/libcarplay_jni.so"
{
  for f in impulse_cp_cluster.c impulse_cp_shim.c; do echo "$(tr -d '\r' < $f | sha256sum | cut -d' ' -f1)  $f"; done
  (cd "$OUT" && for f in libimpulse_cp_cluster.so libcarplay_jni.so; do echo "$(sha256sum < $f | cut -d' ' -f1)  $f"; done)
} > "$OUT/SHA256SUMS"
rm -rf "$TMP"
cat "$OUT/SHA256SUMS"
