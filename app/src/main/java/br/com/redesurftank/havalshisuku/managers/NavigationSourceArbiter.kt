package br.com.redesurftank.havalshisuku.managers

import br.com.redesurftank.havalshisuku.managers.AndroidAutoNavigationTelemetry.Directions

/** A phone projection that can share turn-by-turn guidance. */
enum class NavigationSource { ANDROID_AUTO, CARPLAY }

/**
 * Picks which navigation source owns the navigation outputs. Rule (owner, 2026-11-12): the
 * first source to share active guidance owns them until it stops; the other source is ignored
 * meanwhile. When the owner stops, a source that is still guiding takes over at once.
 *
 * Neither source depends on the other: each only offers its own guidance here. Each source
 * owns its expiry and reports it as an inactive update (Android Auto: 60 s of silence in
 * AndroidAutoNavigationMonitor; CarPlay: 5 s data freshness in CarPlayHudPolicy).
 *
 * Pure and unsynchronised: [NavigationOwnership] serialises it.
 */
class NavigationSourceArbiter {
    /** The source the outputs follow; null when nobody is guiding. */
    var owner: NavigationSource? = null
        private set

    /** Each source's latest ACTIVE guidance, kept so a handover is instant. */
    private val guiding = LinkedHashMap<NavigationSource, Directions>()

    /**
     * Offers [update] from [source]. Returns what the outputs should apply now, or null when the
     * update must be ignored (it comes from the source that does not own the outputs).
     *
     * When the owner stops and the other source is still guiding, the other source's latest
     * guidance is returned instead of the stop, so the outputs switch without a gap.
     */
    fun offer(source: NavigationSource, update: Directions): Directions? {
        if (update.active) {
            // Frozen copy: the caller may reuse its lane lists after this returns.
            guiding[source] = update.copy(lanes = update.lanes.map { it.toList() })
            if (owner == null) owner = source
            return if (owner == source) update else null
        }
        guiding.remove(source)
        // A source that doesn't own the outputs cannot clear the owner's guidance.
        if (owner != source) return null
        val next = guiding.entries.firstOrNull()
        owner = next?.key
        return next?.value ?: update
    }
}
