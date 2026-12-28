package br.com.redesurftank.havalshisuku.cameranative;

import android.hardware.HardwareBuffer;

/**
 * The AVM camera (qcarcam input 4) from the vendor AIS client, into 5 AHardwareBuffers the GPU
 * samples directly. See ais_camera.c.
 *
 * <p>Root half (CameraFeedService, root): {@link #nativeOpen()}, {@link #nativeBuffers},
 * {@link #nativeRun} on its own thread, {@link #nativeStop}, then {@link #nativeClose}.
 * Frame records on the socket are three big-endian ints {@link #MAGIC_BUFFER}, buffer index, seq;
 * the app answers with the seq (one big-endian int) once it no longer samples that buffer.
 *
 * <p>App half (GlFanout's GL thread, context current): {@link #nativeGlImport},
 * {@link #nativeGlRelease}.
 */
public final class AisCamera {
    /** "H6CB": a frame is in buffer k. */
    public static final int MAGIC_BUFFER = 0x48364342;
    public static final int WIDTH = 1760;
    public static final int HEIGHT = 720;

    private static boolean loaded;
    private static String loadError;

    private AisCamera() {}

    /** Loads libimpulsecam once; false (see {@link #loadError()}) if it cannot. */
    public static synchronized boolean load() {
        if (loaded) return true;
        if (loadError != null) return false;
        try {
            System.loadLibrary("impulsecam");
            loaded = true;
        } catch (Throwable t) {
            loadError = String.valueOf(t);
        }
        return loaded;
    }

    public static synchronized String loadError() {
        return loadError;
    }

    // Root half.
    /** Opens input 4 into our buffers; 0 on failure ({@link #nativeLastError()}). */
    public static native long nativeOpen();
    public static native String nativeLastError();
    public static native HardwareBuffer[] nativeBuffers(long ctx);
    /** Blocks: 0 = stopped, 1 = peer hung up, 2 = camera errors. */
    public static native int nativeRun(long ctx, int socketFd, int ackTimeoutMs);
    public static native void nativeStop(long ctx);
    public static native String nativeStats(long ctx);
    /** Only after {@link #nativeRun} returned. */
    public static native void nativeClose(long ctx);

    // App half.
    /** Binds {@code buffer} to {@code texture} (GL_TEXTURE_EXTERNAL_OES); the EGLImage, or 0. */
    public static native long nativeGlImport(HardwareBuffer buffer, int texture);
    public static native void nativeGlRelease(long image);
}
