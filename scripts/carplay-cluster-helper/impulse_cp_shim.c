// Takes the place of libcarplay_jni.so in the mounted copy of TsCarPlayService's lib/arm64 and depends on
// the OEM library, renamed libcarplay_jni_oem.so (unmodified). JNI_OnLoad and the Java_* functions are
// looked up through this library's handle, which searches its dependencies, so the OEM code runs as is.
// By the time this constructor runs the whole OEM tree is loaded and relocated; it then loads the helper
// when the enable flag exists. A missing or broken helper is ignored and leaves CarPlay stock.
// No APK change is needed, so CarPlayPatchManager's own patch and its version pins stay untouched.

#include <android/log.h>
#include <dlfcn.h>
#include <unistd.h>

#define FLAG "/data/local/tmp/impulse-carplay-cluster.enable"

__attribute__((constructor)) static void impulse_cp_shim_init(void) {
    if (access(FLAG, F_OK) != 0) return;
    if (!dlopen("libimpulse_cp_cluster.so", RTLD_NOW))
        __android_log_print(ANDROID_LOG_WARN, "ImpulseCpCluster", "helper not loaded: %s", dlerror());
}
