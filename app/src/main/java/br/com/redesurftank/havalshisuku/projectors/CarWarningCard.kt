package br.com.redesurftank.havalshisuku.projectors

/**
 * Whether the car itself has a warning card on the cluster right now
 * (docs/architecture/cluster-warning-visibility.md).
 *
 * ClusterService forwards the cluster host's warning message as two callback messages:
 * - [MSG_CARD] (141): 1 when the message carries a real warning id; 0 when it carries "none" *or no
 *   id at all* (a detail changed: door, unlock %).
 * - [MSG_IDS] (74): every id seen so far, sent only when the message carries an id.
 *
 * So a 74 confirms the 141 just before it, and a 141=0 with no 74 is ignored.
 *
 * After registering, the service replays its cached values in no useful order ([onRegistered]). There a 1 is
 * always true, but a 0 may be a leftover detail update, so it is only believed when nothing
 * contradicts it: see [resolveReplay].
 *
 * Thread-safe: the replay and the live messages arrive on different binder threads.
 */
internal class CarWarningCardTracker {
    enum class Source { LIVE, REPLAY }

    /** [visible] null: the car's state is not known, use the CAN key rules. */
    data class Change(
            val visible: Boolean?,
            val previous: Boolean?,
            val source: Source,
            /** Ids never seen before this message; a repeated warning names none. */
            val newIds: List<Int>,
            /** 141=0 messages ignored since the last change. */
            val ignoredZeros: Int
    )

    private var visible: Boolean? = null
    private var pendingCard: Int? = null
    private var ids: List<Int> = emptyList()
    private var ignoredZeros = 0
    private var replayUntilMs = 0L
    private var replayCard: Int? = null
    private var replayIds: List<Int>? = null

    val state: Boolean?
        @Synchronized get() = visible

    /** Call just before registering the callback: its replay follows. */
    @Synchronized
    fun onRegistered(nowMs: Long) {
        pendingCard = null
        replayCard = null
        replayIds = null
        replayUntilMs = nowMs + REPLAY_MAX_MS
    }

    /** ClusterService went away: whatever it last said no longer counts. */
    @Synchronized
    fun onServiceLost(): Change? {
        val previous = visible
        visible = null
        pendingCard = null
        ids = emptyList()
        replayUntilMs = 0L
        return if (previous == null) null else change(previous, Source.LIVE, emptyList())
    }

    @Synchronized
    fun onCard(value: Int, nowMs: Long): Change? {
        if (inReplay(nowMs)) {
            if (replayCard == null) {
                replayCard = value
                return resolveReplay()
            }
        }
        if (pendingCard == 0) ignoredZeros++
        pendingCard = value
        return null
    }

    @Synchronized
    fun onIds(value: IntArray, nowMs: Long): Change? {
        val current = value.toList()
        if (inReplay(nowMs) && replayIds == null) {
            replayIds = current
            return resolveReplay()
        }
        // A list without its 141 cannot say anything (never seen live).
        val card = pendingCard ?: return null
        pendingCard = null
        val newIds = (current - ids.toSet()).filter(::isRealId)
        ids = current
        val previous = visible
        visible = card == 1
        if (visible == previous && newIds.isEmpty()) return null
        return change(previous, Source.LIVE, newIds)
    }

    private fun inReplay(nowMs: Long) = nowMs < replayUntilMs

    /**
     * Both cached values are in. A card is up if the cache says 1, or if it names warnings and never
     * a clear ([NO_WARNING_ID]). Any other 0 is ambiguous: keep what is already known.
     */
    private fun resolveReplay(): Change? {
        val card = replayCard ?: return null
        val cachedIds = replayIds ?: return null
        replayUntilMs = 0L
        pendingCard = null
        ids = cachedIds
        val neverCleared = cachedIds.any(::isRealId) && NO_WARNING_ID !in cachedIds
        if (card != 1 && !neverCleared) return null
        val previous = visible
        visible = true
        return if (previous == true) null else change(previous, Source.REPLAY, emptyList())
    }

    private fun change(previous: Boolean?, source: Source, newIds: List<Int>): Change =
            Change(visible, previous, source, newIds, ignoredZeros).also { ignoredZeros = 0 }

    private fun isRealId(id: Int) = id != 0 && id != NO_WARNING_ID

    companion object {
        const val MSG_CARD = 141
        const val MSG_IDS = 74
        const val NO_WARNING_ID = 0xffff

        /** The replay takes milliseconds; past this, every message is live. */
        const val REPLAY_MAX_MS = 1_500L
    }
}

/** The one tracker, fed by ServiceManager's cluster callback and read by the cluster projector. */
object CarWarningCard {
    /**
     * Off = parked: the car's card is only logged (`cluster_car_warning_card`) and the badge follows
     * the CAN key rules alone, as before 2026-12-14.
     */
    private const val DRIVES_BADGE = true

    private val tracker = CarWarningCardTracker()

    /** True/false when the car says so, null when unknown (or parked): use the CAN key rules. */
    @JvmStatic
    val badge: Boolean?
        get() = if (DRIVES_BADGE) tracker.state else null

    @JvmStatic
    fun onRegistered(nowMs: Long) = tracker.onRegistered(nowMs)

    /** @return log details when the card state changed, else null. */
    @JvmStatic
    fun onMessage(msgId: Int, intValue: Int, intArray: IntArray?, nowMs: Long): Map<String, Any>? =
            when (msgId) {
                CarWarningCardTracker.MSG_CARD -> tracker.onCard(intValue, nowMs)
                CarWarningCardTracker.MSG_IDS -> tracker.onIds(intArray ?: IntArray(0), nowMs)
                else -> null
            }?.let(::details)

    @JvmStatic
    fun onServiceLost(): Map<String, Any>? = tracker.onServiceLost()?.let(::details)

    private fun details(change: CarWarningCardTracker.Change): Map<String, Any> =
            mapOf(
                    "visible" to (change.visible?.toString() ?: "unknown"),
                    "previous" to (change.previous?.toString() ?: "unknown"),
                    "source" to change.source.name.lowercase(),
                    "newIds" to change.newIds.joinToString("/").ifEmpty { "none" },
                    "ignoredZeros" to change.ignoredZeros
            )
}
