#!/usr/bin/env python3
"""Add the Impulse CarPlay cluster helper loader to a decoded TsCarPlayService (apktool d -r).

Stage 1 of docs/architecture/carplay-early-mount-cluster.md. CarPlayNative's private constructor
loads carplay_jni, whose NEEDED chain (libCarPlayAPI -> libcarplaystack -> libAirPlay_ts) brings the
whole OEM stack into memory before any native method runs. Right after that call this patch invokes
ImpulseClusterHelper.load(), which loads libimpulse_cp_cluster only when the enable flag file exists
and swallows every Throwable, so a missing or failing helper leaves CarPlay stock.

Prints "patched" or "already-patched"; exits non-zero on any unexpected input.
"""
from __future__ import annotations

import sys
from pathlib import Path

HELPER_CLASS = "Lcom/ts/carplay/experimental/ImpulseClusterHelper;"
CALL = f"    invoke-static {{}}, {HELPER_CLASS}->load()V"
ANCHOR = (
    '    const-string v0, "carplay_jni"\n'
    "\n"
    "    invoke-static {v0}, Ljava/lang/System;->loadLibrary(Ljava/lang/String;)V\n"
)

HELPER_SMALI = """.class public final Lcom/ts/carplay/experimental/ImpulseClusterHelper;
.super Ljava/lang/Object;
.source "ImpulseClusterHelper.java"


# static fields
.field private static final FLAG:Ljava/lang/String; = "/data/local/tmp/impulse-carplay-cluster.enable"

.field private static final LIBRARY:Ljava/lang/String; = "impulse_cp_cluster"


# direct methods
.method private constructor <init>()V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method

.method public static load()V
    .locals 2

    :try_start_0
    new-instance v0, Ljava/io/File;

    const-string v1, "/data/local/tmp/impulse-carplay-cluster.enable"

    invoke-direct {v0, v1}, Ljava/io/File;-><init>(Ljava/lang/String;)V

    invoke-virtual {v0}, Ljava/io/File;->isFile()Z

    move-result v0

    if-eqz v0, :cond_0

    const-string v0, "impulse_cp_cluster"

    invoke-static {v0}, Ljava/lang/System;->loadLibrary(Ljava/lang/String;)V
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    :cond_0
    return-void

    :catchall_0
    move-exception v0

    return-void
.end method
"""


def patch(decoded: Path) -> str:
    native = decoded / "smali" / "com" / "ts" / "android" / "carplay" / "CarPlayNative.smali"
    helper = decoded / "smali" / "com" / "ts" / "carplay" / "experimental" / "ImpulseClusterHelper.smali"
    if not native.is_file():
        raise SystemExit("CarPlayNative.smali not found: not a decoded TsCarPlayService")
    source = native.read_text(encoding="utf-8")
    if CALL in source:
        if not helper.is_file() or helper.read_text(encoding="utf-8") != HELPER_SMALI:
            raise SystemExit("loader call present but helper class missing or different")
        return "already-patched"
    if source.count(ANCHOR) != 1:
        raise SystemExit("expected exactly one carplay_jni loadLibrary anchor in CarPlayNative")
    native.write_text(source.replace(ANCHOR, ANCHOR + "\n" + CALL + "\n", 1), encoding="utf-8", newline="\n")
    helper.parent.mkdir(parents=True, exist_ok=True)
    helper.write_text(HELPER_SMALI, encoding="utf-8", newline="\n")
    return "patched"


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("usage: patch_cluster_helper_loader.py DECODED_DIR")
    print(patch(Path(sys.argv[1])))
