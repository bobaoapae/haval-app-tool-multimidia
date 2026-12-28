#!/system/bin/sh
# Binds the staged CarPlay patches (and the cluster helper) before the CarPlay processes start, so
# the boot needs no host reload. Root, over local telnet, from CarPlayEarlyMount at Impulse start.
# usage: carplay-early-mount.sh [HELPER_DIR HELPER_VERSION]
# Prints one CP_ result: CP_EARLY, CP_LATE (a CarPlay process was already up: nothing done),
# CP_RACE (one started while binding: Impulse reloads the host as before), CP_NO_SOURCE, CP_FAIL.
# Same binds as CarPlayPatchManager.applyMounts(); the staged files are the ones Impulse verified.
trap '' HUP
STAGE=/data/local/tmp/carplay_patches
APP=$STAGE/TsCarPlayApp.apk
SVC=$STAGE/TsCarPlayService.apk
VAPP=/system/app/TsCarPlayApp/TsCarPlayApp.apk
VSVC=/vendor/app/TsCarPlayService/TsCarPlayService.apk
OAPP=/system/app/TsCarPlayApp/oat
OSVC=/vendor/app/TsCarPlayService/oat
note() {
    echo "$1 $(cut -d' ' -f1 /proc/uptime)" >> /data/local/tmp/carplay-early.log
    echo "$1"
}
running() { pidof com.ts.carplay >/dev/null 2>&1 || pidof com.ts.carplay.app >/dev/null 2>&1; }
mounted() { grep -qF " $1 " /proc/mounts; }

[ -f $APP ] && [ -f $SVC ] || { note CP_NO_SOURCE; exit 0; }
if running; then note CP_LATE; exit 0; fi
mounted $VAPP || mount --bind $APP $VAPP || { note "CP_FAIL app"; exit 0; }
mounted $VSVC || mount --bind $SVC $VSVC || { note "CP_FAIL service"; exit 0; }
if [ -d $OAPP ] && ! mounted $OAPP; then mount --bind $STAGE/empty_oat $OAPP; fi
if [ -d $OSVC ] && ! mounted $OSVC; then mount --bind $STAGE/empty_oat $OSVC; fi
rm -f /data/dalvik-cache/arm/*TsCarPlay* /data/dalvik-cache/arm64/*TsCarPlay* 2>/dev/null
HELPER=CPCL_SKIPPED
if [ -n "$1" ] && [ -n "$2" ] && [ -f "$1/carplay-cluster-mount.sh" ]; then
    HELPER=$(sh "$1/carplay-cluster-mount.sh" mount "$1" "$2" 2>&1 | grep CPCL_ | tail -1)
fi
if running; then note "CP_RACE $HELPER"; exit 0; fi
note "CP_EARLY $HELPER"
