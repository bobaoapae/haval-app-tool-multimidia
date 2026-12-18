// IImpulseHubCallback.aidl — implemented by the client; Impulse calls it. Copied verbatim into clients.
package br.com.redesurftank.havalshisuku.streams;

oneway interface IImpulseHubCallback {
    /** A stream's state changed: StreamProtocol.STATE_UNAVAILABLE / STATE_AVAILABLE / STATE_LIVE. */
    void onStreamState(String streamId, int state) = 1;
}
