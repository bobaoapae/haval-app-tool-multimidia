// ICameraFeedService.aidl — Impulse-internal: the Shizuku (root) user service behind the camera stream.
package br.com.redesurftank.havalshisuku.streams;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;

interface ICameraFeedService {
    // Transaction reserved by Shizuku so it can stop the user service.
    void destroy() = 16777114;
    /** Start qcarcam input 4 and return the read end of the frame stream (see CameraFeedService). */
    ParcelFileDescriptor open(int every) = 1;
    void close() = 2;
    /**
     * Direct mode (libimpulsecam): open input 4 into GPU buffers and return the app's end of a
     * socket carrying "frame in buffer k" records (AisCamera). Null when direct mode is not
     * possible: then directBuffers() says why and the caller falls back to open().
     */
    ParcelFileDescriptor openDirect() = 3;
    /** After openDirect: "buffers" (HardwareBuffer[]), "width", "height"; or "error". */
    Bundle directBuffers() = 4;
}
