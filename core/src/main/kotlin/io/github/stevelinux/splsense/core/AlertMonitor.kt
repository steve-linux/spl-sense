package io.github.stevelinux.splsense.core

/** Warn when LAeq,1s stays at or above [thresholdDb] for [holdSeconds] in a row. */
data class AlertRule(val thresholdDb: Int, val holdSeconds: Int)

data class AlertStatus(
    val rule: AlertRule,
    val active: Boolean = false,
    /** Times the rule was met. */
    val events: Int = 0,
    /** Total time at or above the threshold, short bursts included. */
    val secondsAbove: Int = 0,
)

class AlertMonitor(rule: AlertRule) {
    var status = AlertStatus(rule)
        private set
    private var above = 0
    private var below = 0

    /** Takes one LAeq,1s value; returns true when a new event begins. */
    fun add(laeq: Double): Boolean {
        val rule = status.rule
        if (laeq >= rule.thresholdDb) {
            above++
            below = 0
            val begins = !status.active && above >= rule.holdSeconds
            status = status.copy(
                active = status.active || begins,
                events = status.events + if (begins) 1 else 0,
                secondsAbove = status.secondsAbove + 1,
            )
            return begins
        }
        above = 0
        // A noise that hovers around the threshold is one event, not many.
        if (++below >= RELEASE_SECONDS) status = status.copy(active = false)
        return false
    }

    private companion object {
        const val RELEASE_SECONDS = 3
    }
}
