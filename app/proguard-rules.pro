-keep class com.autolink.** { *; }
-keepnames class com.autolink.**
-keepclassmembers class com.autolink.** { *; }
-keepclassmembers enum com.autolink.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    public *;
}
-keepclassmembers class com.autolink.** implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator CREATOR;
}

# Preview/release builds must not emit diagnostic logcat output. The debug and internalDebug
# variants keep logs available for bench/central diagnostics.
-maximumremovedandroidloglevel 7
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
    public static *** w(...);
    public static *** e(...);
    public static *** wtf(...);
    public static *** println(...);
    public static *** isLoggable(...);
    public static *** getStackTraceString(...);
}

# Shizuku loads the camera feed user service by class name (streams/CameraSource.args).
-keep class br.com.redesurftank.havalshisuku.streams.CameraFeedService { public <init>(); public *; }
-keep class br.com.redesurftank.havalshisuku.diagnostics.speed.FdbusSpeedProcess { public static void main(java.lang.String[]); }
# Run as root by app_process (CameraGuideLines): main() must keep its name.
-keep class br.com.redesurftank.havalshisuku.streams.GuideLinesTool { public static void main(java.lang.String[]); }
-keep class br.com.redesurftank.havalshisuku.managers.CameraViewTool { public static void main(java.lang.String[]); }
-keep class br.com.redesurftank.havalshisuku.streams.ICameraFeedService** { *; }
