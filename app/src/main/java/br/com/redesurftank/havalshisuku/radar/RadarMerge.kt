package br.com.redesurftank.havalshisuku.radar

/** Stable closest-pair matching. No transitive clusters or cardinality maximization. */
internal object RadarMerge {
    private const val MAX_PAIRS = 250_000
    private const val MAX_EXAMINED = 1_000_000
    data class Pairing(val left: Int, val right: Int, val distance: Double)

    fun key(c: RadarCamera): String = listOf(c.lat, c.lon, c.limitKmh, c.bearing,
        c.bidirectional, c.kind, c.source.code, c.effectiveDirectionBasis,
        c.origins.map { it.toString() }.sorted().joinToString(";")).joinToString("|")

    fun compatible(a: RadarCamera, b: RadarCamera, angle: Float): Boolean {
        if (a.kind != null && b.kind != null && a.kind != b.kind) return false
        val x = a.enforcedBearing ?: return true
        val y = b.enforcedBearing ?: return true
        val axis = a.bidirectional || b.bidirectional
        return RadarGeo.angleDiff(x, y) <= angle || (axis && RadarGeo.angleDiff(x + 180f, y) <= angle)
    }

    fun pair(left: List<RadarCamera>, right: List<RadarCamera>, radius: Double,
        angle: Float, originalPositions: Boolean = false, strictLimit: Boolean = true): List<Pairing> {
        val anchors = ArrayList<RadarCamera>()
        val owners = ArrayList<Int>()
        right.forEachIndexed { i, c ->
            val positions = if (originalPositions) c.observations.map { it.camera() } else listOf(c)
            positions.forEach { anchors.add(it); owners.add(i) }
        }
        val index = RadarIndex(anchors)
        val candidates = HashMap<Long, Pairing>()
        var examined = 0
        left.forEachIndexed { li, a ->
            for (ai in index.candidates(a.lat, a.lon, radius)) {
                if (++examined > MAX_EXAMINED) {
                    require(!strictLimit) { "Base muito concentrada para mescla automática." }
                    return emptyList()
                }
                val anchor = anchors[ai]
                val d = RadarGeo.distanceM(a.lat, a.lon, anchor.lat, anchor.lon)
                if (d > radius) continue
                val ri = owners[ai]
                val b = right[ri]
                if (!compatible(a, b, angle) || !compatible(a, anchor, angle)) continue
                // An observation can match either anchor but must stay within the distance
                // limit of every member of the group.
                if (originalPositions && b.origins.size > 1 && b.observations.any {
                    RadarGeo.distanceM(a.lat, a.lon, it.lat, it.lon) > RadarSources.MERGE_RADIUS_M
                }) continue
                val id = (li.toLong() shl 32) xor ri.toLong()
                val old = candidates[id]
                if (old == null && candidates.size >= MAX_PAIRS) {
                    require(!strictLimit) { "Base muito concentrada para mescla automática." }
                    // Public-source loading remains available: retain all observations
                    // separately rather than crash or keep a partial, order-dependent merge.
                    return emptyList()
                }
                if (old == null || d < old.distance) candidates[id] = Pairing(li, ri, d)
            }
        }
        val lk = left.map(::key); val rk = right.map(::key)
        val edges = candidates.values.sortedWith(compareBy<Pairing> { it.distance }
            .thenBy { lk[it.left] }.thenBy { rk[it.right] })
        val usedLeft = BooleanArray(left.size); val usedRight = BooleanArray(right.size)
        return edges.filter { e ->
            if (usedLeft[e.left] || usedRight[e.right]) false else {
                usedLeft[e.left] = true; usedRight[e.right] = true; true
            }
        }
    }

    fun origins(a: RadarCamera, b: RadarCamera) = (a.observations + b.observations)
        .distinct().sortedWith(compareBy<RadarCamera.Observation> { it.source.code }.thenBy { it.lat }.thenBy { it.lon })
}
