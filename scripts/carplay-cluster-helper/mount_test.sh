#!/system/bin/sh
# Manual test of the CarPlay cluster helper on the head unit (root, car parked, no reboot needed).
# Usage: sh mount_test.sh on|off|status. A reboot undoes the mount.
#
# Bind-mounts a copy of TsCarPlayService's lib/arm64 whose libcarplay_jni.so is the loader shim; the OEM
# library sits next to it as libcarplay_jni_oem.so. The APK is not touched, so Impulse's own
# CarPlayPatchManager mount (and its host reloads) keep working with the helper in place.
# If the new host does not come up with the hooks installed, everything is put back.

PUSH=/data/local/tmp/impulse-cp-push
STAGE=/data/local/tmp/impulse-cp-stage/lib/arm64
VLIB=/vendor/app/TsCarPlayService/lib/arm64
FLAG=/data/local/tmp/impulse-carplay-cluster.enable
DIR=/data/local/tmp/impulse-carplay-cluster
OEM_JNI_SHA=82ccd47414d09e40f2d6df6eda82a52354943bdc3ee3681793469feeed05281f
say() { echo "CP $*"; }
sha() { sha256sum "$1" 2>/dev/null | cut -d' ' -f1; }
mounted() { grep -q " $VLIB " /proc/mounts; }

restart_host() {
  OLD=$(pidof com.ts.carplay)
  [ -n "$OLD" ] && kill -TERM $OLD
  i=0; NEW=
  while [ $i -lt 60 ]; do
    NEW=$(pidof com.ts.carplay); [ -n "$NEW" ] && [ "$NEW" != "$OLD" ] && break
    NEW=; i=$((i+1)); sleep 0.25
  done
  if [ -z "$NEW" ]; then
    am startservice -n com.ts.carplay/.CarPlayService >/dev/null 2>&1; sleep 3; NEW=$(pidof com.ts.carplay)
  fi
  say "host old=$OLD new=$NEW"
}

off() {
  rm -f "$FLAG"
  mounted && umount -l "$VLIB"
  say "unmounted vendor jni=$(sha "$VLIB/libcarplay_jni.so" | cut -c1-16)"
  restart_host
}

case "$1" in
on)
  for f in libcarplay_jni.so libimpulse_cp_cluster.so config; do [ -f "$PUSH/$f" ] || { say "FAIL missing $PUSH/$f"; exit 1; }; done
  # The stock directory is the source even when an older test copy is mounted over it.
  mounted && umount -l "$VLIB"
  mounted && { say "FAIL still mounted"; exit 1; }
  [ "$(sha "$VLIB/libcarplay_jni.so")" = "$OEM_JNI_SHA" ] || { say "FAIL stock jni is $(sha "$VLIB/libcarplay_jni.so")"; exit 1; }
  # A new inode set every time: a running host may still map the old files.
  rm -rf "$STAGE"; mkdir -p "$STAGE" || { say "FAIL mkdir"; exit 1; }
  cp -a "$VLIB"/. "$STAGE/" || { say "FAIL copy"; exit 1; }
  mv "$STAGE/libcarplay_jni.so" "$STAGE/libcarplay_jni_oem.so" || { say "FAIL rename"; exit 1; }
  cp "$PUSH/libcarplay_jni.so" "$PUSH/libimpulse_cp_cluster.so" "$STAGE/" || { say "FAIL copy helper"; exit 1; }
  [ "$(sha "$STAGE/libcarplay_jni_oem.so")" = "$OEM_JNI_SHA" ] || { say "FAIL oem copy differs"; exit 1; }
  chmod 755 /data/local/tmp/impulse-cp-stage /data/local/tmp/impulse-cp-stage/lib "$STAGE"; chmod 644 "$STAGE"/*.so
  chcon u:object_r:vendor_app_file:s0 "$STAGE" "$STAGE"/*.so 2>/dev/null
  mount --bind "$STAGE" "$VLIB" || { say "FAIL mount"; exit 1; }
  mkdir -p "$DIR"; chmod 777 "$DIR"; rm -f "$DIR/status.log" "$DIR/alt.h264"
  cp "$PUSH/config" "$FLAG"; chmod 644 "$FLAG"
  restart_host
  i=0
  while [ $i -lt 40 ]; do grep -q " installed stage=" "$DIR/status.log" 2>/dev/null && break; i=$((i+1)); sleep 0.5; done
  sleep 8
  P=$(pidof com.ts.carplay)
  if grep -q " installed stage=" "$DIR/status.log" 2>/dev/null && [ -n "$P" ] && [ "$P" = "$NEW" ]; then
    say "OK pid=$P helper=$(grep -c libimpulse_cp_cluster /proc/$P/maps) apk=$(md5sum /vendor/app/TsCarPlayService/TsCarPlayService.apk | cut -c1-32)"
    cut -d' ' -f3- "$DIR/status.log" | while read -r l; do say "st $l"; done
  else
    say "FAIL not healthy pid=$P expected=$NEW"
    cat "$DIR/status.log" 2>/dev/null | while read -r l; do say "st $l"; done
    off
  fi
  ;;
off) off ;;
status)
  P=$(pidof com.ts.carplay)
  say "pid=$P mounted=$(mounted && echo 1 || echo 0) helper=$(grep -c libimpulse_cp_cluster /proc/$P/maps) flag=$([ -f $FLAG ] && echo 1 || echo 0)"
  say "apk=$(md5sum /vendor/app/TsCarPlayService/TsCarPlayService.apk | cut -c1-32)"
  cut -d' ' -f1,3- "$DIR/status.log" 2>/dev/null | tail -80 | while read -r l; do say "st $l"; done
  ls -la "$DIR" | while read -r l; do say "ls $l"; done
  ls -t /data/tombstones 2>/dev/null | head -2 | while read -r l; do say "tomb $l $(stat -c %y /data/tombstones/$l | cut -c1-19)"; done
  ;;
*) say "usage: on|off|status" ;;
esac
