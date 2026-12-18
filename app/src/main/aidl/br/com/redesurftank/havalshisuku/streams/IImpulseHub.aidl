// IImpulseHub.aidl — Impulse's stream and root-action API for registered client apps.
//
// Copied verbatim into every client (same package, same file): the binder descriptor is the
// package + interface name, so a client's copy must not move or be renamed.
//
// Every call that grants anything takes `caller`: a PendingIntent the client created. Its
// creator is filled in by the system, so Impulse can check it against ImpulseApiCallers and
// against the binder's calling uid. See ImpulseHubService.
package br.com.redesurftank.havalshisuku.streams;

import android.app.PendingIntent;
import android.os.Bundle;
import android.view.Surface;
import br.com.redesurftank.havalshisuku.streams.IImpulseHubCallback;

interface IImpulseHub {
    /** StreamProtocol.API_VERSION of this Impulse. Needs no identity. */
    int getApiVersion() = 1;

    /**
     * Follow stream availability. Returns the current state of every stream (stream id -> state)
     * and then reports changes on `callback` until unsubscribe, or until the callback's process
     * dies. Null when the caller is not a registered client.
     */
    Bundle subscribe(in PendingIntent caller, IImpulseHubCallback callback) = 2;
    void unsubscribe(IImpulseHubCallback callback) = 3;

    /**
     * Draw `streamId` into `surface` (on the GPU, in Impulse) until detach, or until the process
     * that owns `callback` dies. `variant` picks what part of the stream is drawn (see
     * StreamProtocol); `maxFps` caps how often this surface is redrawn (0 = the stream's rate).
     * Returns a handle > 0, or a StreamProtocol.ERR_* value.
     */
    int attach(in PendingIntent caller, IImpulseHubCallback callback, String streamId,
            in Surface surface, String variant, int maxFps) = 4;
    void setVariant(int handle, String variant) = 5;
    void detach(int handle) = 6;

    /** Root actions, run by Impulse's Shizuku. 0 = done/started, otherwise StreamProtocol.ERR_*. */
    int reboot(in PendingIntent caller) = 7;
    int shareFile(in PendingIntent caller, String component, String path) = 8;
    /** Open (true) or close the OEM surround view (sys.avm.preview_control_action). */
    int setSurroundView(in PendingIntent caller, boolean open) = 9;
}
