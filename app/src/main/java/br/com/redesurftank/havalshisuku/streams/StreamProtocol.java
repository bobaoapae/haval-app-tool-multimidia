package br.com.redesurftank.havalshisuku.streams;

/**
 * Constants of the {@link IImpulseHub} contract. Copied verbatim into every client, next to its
 * copies of the AIDL files: both sides have to agree on these, and this is the one place they live.
 * Plain Java on purpose, so a Java client can carry the same file.
 */
public final class StreamProtocol {
    private StreamProtocol() {}

    /** Raised whenever the contract changes; a client checks {@code getApiVersion() >= } what it needs. */
    public static final int API_VERSION = 1;

    /** Bind with {@code new Intent(ACTION_HUB).setPackage(IMPULSE_PACKAGE)}. */
    public static final String ACTION_HUB = "br.com.redesurftank.havalshisuku.ACTION_IMPULSE_HUB";
    public static final String IMPULSE_PACKAGE = "br.com.redesurftank.havalshisuku";

    // ── Streams ──────────────────────────────────────────────────────────────

    /**
     * The OEM surround view as the AVM draws it (qcarcam input 4): bird's-eye on the left,
     * the camera view the AVM has selected on the right.
     */
    public static final String STREAM_CAMERA = "camera";
    /** The Android Auto map, from AA's cluster video. Live only while AA sends that stream. */
    public static final String STREAM_MAP = "map";

    /** Camera: the bird's-eye pane only. */
    public static final String VARIANT_BIRDSEYE = "birdseye";
    /** Camera: the selected camera view only (rear/front/side, whatever the AVM shows). */
    public static final String VARIANT_CAMERA = "camera";
    /** Camera: both panes; map: the whole band. */
    public static final String VARIANT_FULL = "full";

    /** Nothing to show and nothing can be attached right now. */
    public static final int STATE_UNAVAILABLE = 0;
    /** Can be attached; frames start when someone does (the camera starts on demand). */
    public static final int STATE_AVAILABLE = 1;
    /** Frames are flowing. */
    public static final int STATE_LIVE = 2;

    // ── Errors (negative so they never collide with a handle) ────────────────

    /** The caller is not a registered client, or did not prove it is. */
    public static final int ERR_NOT_ALLOWED = -1;
    public static final int ERR_BAD_ARGUMENT = -2;
    /** The stream does not exist or cannot be served on this unit. */
    public static final int ERR_UNAVAILABLE = -3;
    /** Impulse could not run the action (Shizuku down, command refused). */
    public static final int ERR_FAILED = -4;
}
