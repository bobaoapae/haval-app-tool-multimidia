package br.com.redesurftank.havalshisuku.managers

import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry.Directions

/**
 * Pure decision half of [NavigationOwnership]: who owns navigation, what the HUD gets, and what
 * the theme key `app.navigation.directions` gets. Unsynchronised; the wrapper serialises it.
 *
 * The theme side reuses Android Auto's existing throttled [AndroidAutoNavigationTelemetry.Publisher]
 * unchanged, so with Android Auto alone the published sequence is the same as before.
 */
class NavigationOwnershipCore(
    private val publisher: AndroidAutoNavigationTelemetry.Publisher = AndroidAutoNavigationTelemetry.Publisher()
) {
    /** What one accepted offer produces. [source] is where [shown] came from. */
    data class Outcome(
        val shown: Directions,
        val source: NavigationSource,
        val ownerBefore: NavigationSource?,
        val ownerAfter: NavigationSource?,
        /** JSON for the theme key now, or null while the throttle holds it (see [flushPending]). */
        val themeJson: String?
    ) {
        val ownerChanged: Boolean get() = ownerBefore != ownerAfter
    }

    private val arbiter = NavigationSourceArbiter()

    val owner: NavigationSource? get() = arbiter.owner

    /** The map on display 3 follows the owner; nobody guiding leaves each source's own gates in charge. */
    fun mayShowMap(source: NavigationSource): Boolean = arbiter.owner.let { it == null || it == source }

    /**
     * [force] publishes at once, bypassing the throttle: Android Auto's session stop, which has
     * always reset the publisher and sent the inactive payload straight away.
     */
    fun offer(source: NavigationSource, update: Directions, nowMs: Long, force: Boolean = false): Outcome? {
        val before = arbiter.owner
        val shown = arbiter.offer(source, update) ?: return null
        val after = arbiter.owner
        val json = when {
            force && !shown.active -> {
                publisher.reset()
                shown.toJson()
            }
            // A new owner or a forced update starts the throttle over, so it shows at once.
            force || after != before -> {
                publisher.reset()
                publisher.onUpdate(shown, nowMs) ?: shown.toJson()
            }
            else -> publisher.onUpdate(shown, nowMs)
        }
        return Outcome(shown, after ?: before ?: source, before, after, json)
    }

    fun flushPending(nowMs: Long): String? = publisher.flushPending(nowMs)

    fun lastJson(): String = publisher.lastJson()

    /** App start: nothing is guiding yet; themes get the inactive payload. */
    fun resetToInactive(): String {
        publisher.reset()
        return AndroidAutoNavigationTelemetry.inactive().toJson()
    }
}
