#!/system/bin/sh
# Mounts the CarPlay cluster helper (docs/architecture/carplay-early-mount-cluster.md). Root.
# usage: carplay-cluster-mount.sh mount SOURCE_DIR VERSION | unmount | config SOURCE_DIR
#
# Only TsCarPlayService's lib/arm64 is covered, by a copy whose libcarplay_jni.so is the loader shim and
# whose OEM library sits next to it as libcarplay_jni_oem.so. The APK is not touched. Never restarts a
# process: the host that starts next loads the helper. Prints exactly one CPCL_ result.
VLIB=/vendor/app/TsCarPlayService/lib/arm64
BASE=/data/local/tmp/impulse-cp-cluster
DIR=/data/local/tmp/impulse-carplay-cluster
FLAG=$DIR.enable
OLD=/data/local/tmp/impulse-cp-stage
done_() { echo "CPCL_$*"; exit 0; }
sha() { sha256sum "$1" 2>/dev/null | cut -d' ' -f1; }
mounted() { grep -q " $VLIB " /proc/mounts; }
config() {
  mkdir -p $DIR; chmod 777 $DIR
  cp "$1/config" $FLAG.new && chmod 644 $FLAG.new && mv -f $FLAG.new $FLAG
}

case "$1" in
unmount)
  rm -f $FLAG
  mounted && umount -l $VLIB
  mounted && done_ FAIL still-mounted
  done_ UNMOUNTED
  ;;
config)
  config "$2" || done_ FAIL config
  done_ CONFIG
  ;;
mount)
  SRC="$2"; VERSION="$3"
  # First mount of this boot: a fresh start for the crash guard, and no leftovers of older versions.
  if ! mounted; then rm -f $DIR/starts; rm -rf $BASE $OLD; fi
  if mounted && [ "$(cat $VLIB/.impulse-version 2>/dev/null)" = "$VERSION" ]; then
    config "$SRC" || done_ FAIL config
    done_ ALREADY
  fi
  mounted && umount -l $VLIB
  mounted && done_ FAIL still-mounted
  # The exact OEM libraries the helper was written against; anything else stays stock.
  while read -r want name; do
    [ -n "$name" ] || continue
    [ "$(sha $VLIB/$name)" = "$want" ] || { rm -f $FLAG; done_ UNSUPPORTED $name; }
  done <<LIBS
82ccd47414d09e40f2d6df6eda82a52354943bdc3ee3681793469feeed05281f libcarplay_jni.so
8d4c1fe001d3e8bf1299438a96ca07e12470bc60d75d0d52fe89fe5d18f85931 libcarplaystack.so
818cf91d3bac8f807328c58189db8cbcaa3e604e7263031d1b2257eebf2ff477 libAirPlay_ts.so
8466bd2e24e3f8eb0217d33686d03b54806993074c3c33d3a1e5608fdd90fed0 libCoreUtils_ts.so
53802a8ba223076ec60980233ebcaa7f824d1a5b1137b9eeb0412dbe37e85b44 libcarplay_proxy_ts.so
LIBS
  # A new directory per version: a running host may still map the previous one.
  STAGE=$BASE/$VERSION
  rm -rf $STAGE; mkdir -p $STAGE || done_ FAIL mkdir
  cp -a $VLIB/. $STAGE/ || done_ FAIL copy
  mv $STAGE/libcarplay_jni.so $STAGE/libcarplay_jni_oem.so || done_ FAIL rename
  cp "$SRC/libcarplay_jni.so" "$SRC/libimpulse_cp_cluster.so" $STAGE/ || done_ FAIL helper
  echo "$VERSION" > $STAGE/.impulse-version
  chmod 755 $BASE $STAGE; chmod 644 $STAGE/*.so $STAGE/.impulse-version
  chcon u:object_r:vendor_app_file:s0 $STAGE $STAGE/*.so 2>/dev/null
  mount --bind $STAGE $VLIB || { rm -f $FLAG; done_ FAIL mount; }
  [ "$(cat $VLIB/.impulse-version 2>/dev/null)" = "$VERSION" ] || { umount -l $VLIB; rm -f $FLAG; done_ FAIL verify; }
  config "$SRC" || { umount -l $VLIB; rm -f $FLAG; done_ FAIL config; }
  rm -f $DIR/status.log
  done_ MOUNTED
  ;;
esac
done_ FAIL usage
