package com.turfump.core.delivery

/**
 * Idle → released → in flight → bounce(s) → at batter → in play → dead.
 * Every rule check in the engine hangs off one of these transitions.
 */
class DeliveryStateMachine {
    enum class State { IDLE, IN_FLIGHT, BOUNCED, AT_BATTER, IN_PLAY, DEAD }

    var state: State = State.IDLE
        private set

    private val _events = ArrayList<DeliveryEvent>()
    val events: List<DeliveryEvent> get() = _events

    /** Applies an event. Returns false (and ignores it) when it makes no sense in the current state. */
    fun accept(e: DeliveryEvent): Boolean {
        val next = next(state, e) ?: return false
        if (_events.isNotEmpty() && e.tNanos < _events.last().tNanos) return false
        state = next
        _events += e
        return true
    }

    fun reset() {
        state = State.IDLE
        _events.clear()
    }

    private fun next(s: State, e: DeliveryEvent): State? = when (s) {
        State.IDLE -> if (e is DeliveryEvent.Release) State.IN_FLIGHT else null
        State.IN_FLIGHT, State.BOUNCED -> when (e) {
            is DeliveryEvent.Bounce -> State.BOUNCED
            is DeliveryEvent.ReachedStriker -> State.AT_BATTER
            is DeliveryEvent.BatContact, is DeliveryEvent.PadImpact -> State.IN_PLAY
            // An underarm ball that stops short, or a ball that hits a net before the batter.
            is DeliveryEvent.PanelHit -> State.IN_PLAY
            is DeliveryEvent.BallDead -> State.DEAD
            is DeliveryEvent.BatterGrounded, is DeliveryEvent.BatterUngrounded -> s
            else -> null
        }
        State.AT_BATTER -> when (e) {
            is DeliveryEvent.Release, is DeliveryEvent.ReachedStriker -> null
            is DeliveryEvent.BallDead -> State.DEAD
            else -> State.IN_PLAY
        }
        State.IN_PLAY -> when (e) {
            is DeliveryEvent.Release, is DeliveryEvent.ReachedStriker -> null
            is DeliveryEvent.BallDead -> State.DEAD
            else -> State.IN_PLAY
        }
        State.DEAD -> null
    }
}
