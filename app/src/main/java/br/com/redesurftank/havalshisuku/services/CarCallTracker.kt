package br.com.redesurftank.havalshisuku.services

/** The fields Impulse uses of the car's `ts.car.bluetooth.sdk.phone.CallItem`. */
internal data class CarCallItem(
        val address: String,
        val index: Int,
        val name: String,
        val number: String,
        val state: Int,
        val appCall: Boolean,
        val outgoing: Boolean,
        val creationElapsedMs: Long
) {
    interface Reader {
        fun readInt(): Int
        fun readLong(): Long
        fun readString(): String?
    }

    val pending get() = state in PENDING_STATES
    val ringing get() = state == STATE_INCOMING || state == STATE_WAITING

    companion object {
        // Bluetooth HFP call states, passed through by the car unchanged.
        const val STATE_ACTIVE = 0
        const val STATE_HELD = 1
        const val STATE_DIALING = 2
        const val STATE_ALERTING = 3
        const val STATE_INCOMING = 4
        const val STATE_WAITING = 5
        const val STATE_HELD_BY_RESPONSE = 6
        const val STATE_TERMINATED = 7

        private val PENDING_STATES =
                setOf(STATE_DIALING, STATE_ALERTING, STATE_INCOMING, STATE_WAITING)

        /** Reads one item in the order of CallItem.readFromParcel. A parcelled byte takes a whole int. */
        fun read(parcel: Reader): CarCallItem {
            val address = parcel.readString().orEmpty()
            val index = parcel.readInt()
            val name = parcel.readString().orEmpty().trim().take(100)
            val number = parcel.readString().orEmpty().trim().take(32)
            parcel.readInt() // multi-party
            parcel.readString() // photo: the car never fills it for calls
            parcel.readInt() // contact id
            parcel.readString() // photo format
            val state = parcel.readInt()
            val appCall = parcel.readInt() != 0
            repeat(5) { parcel.readString() } // yellow page, operator, area, country, organisation
            val outgoing = parcel.readInt() != 0
            parcel.readInt() // in-band ring
            return CarCallItem(address, index, name, number, state, appCall, outgoing, parcel.readLong())
        }
    }
}

/**
 * Turns the call lists the car sends (on every change, and about every 2 s during a call) into
 * one snapshot. Single-threaded: the owner calls it from one thread.
 */
internal class CarCallTracker(private val hangUp: (address: String, index: Int) -> Unit) {
    private val calls = linkedMapOf<String, List<CarCallItem>>()
    private val waiting = mutableSetOf<String>()
    private val answeredAt = mutableMapOf<String, Long>()
    private var signature: Any? = null

    var selected: CarCallItem? = null
        private set
    var snapshot = PhoneCallSnapshot.idle
        private set

    fun update(address: String, items: List<CarCallItem>, nowMs: Long): PhoneCallSnapshot {
        val live = items.filter { it.state in CarCallItem.STATE_ACTIVE until CarCallItem.STATE_TERMINATED }
        val gone = calls[address].orEmpty().map(::key) - live.map(::key).toSet()
        waiting.removeAll(gone.toSet())
        gone.forEach { answeredAt.remove(it) }
        if (live.isEmpty()) calls.remove(address) else calls[address] = live

        live.forEach { call ->
            val key = key(call)
            if (call.pending) {
                waiting.add(key)
                answeredAt.remove(key)
            } else if (key !in answeredAt) {
                // Seen being answered: now. Joined midway: the car only has the creation time,
                // which also counts the ringing.
                answeredAt[key] = call.creationElapsedMs
                        .takeIf { key !in waiting && it in 1..nowMs } ?: nowMs
            }
        }
        return publish()
    }

    fun clear(): PhoneCallSnapshot {
        calls.clear()
        waiting.clear()
        answeredAt.clear()
        return publish()
    }

    private fun publish(): PhoneCallSnapshot {
        val call = calls.values.flatten().minByOrNull(::priority)
        selected = call
        val start = call?.let { answeredAt[key(it)] }
        val next = call?.let { listOf(key(it), it.ringing, it.name, it.number, start) }
        if (next == signature) return snapshot
        signature = next
        snapshot = if (call == null) PhoneCallSnapshot.idle else {
            // App calls come with an empty or all-zero number.
            val number = call.number.takeUnless { it.all { digit -> digit == '0' } }.orEmpty()
            PhoneCallSnapshot(
                    state = if (call.ringing) PhoneCallSnapshot.RINGING else PhoneCallSnapshot.ACTIVE,
                    name = call.name.takeUnless { it == call.number }.orEmpty(),
                    number = number,
                    startElapsedMs = start,
                    hangup = if (call.ringing) null else ({ hangUp(call.address, call.index) })
            )
        }
        return snapshot
    }

    private fun priority(call: CarCallItem) = when {
        call.ringing -> 0
        call.state == CarCallItem.STATE_ACTIVE -> 1
        call.pending -> 2
        else -> 3
    }

    private fun key(call: CarCallItem) = "${call.address}/${call.index}"
}
