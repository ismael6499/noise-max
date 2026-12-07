package com.nitsutech.noisemax.shared

enum class DpadDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT,
}

/**
 * Tracks a secret D-pad key sequence (default: UP, DOWN, LEFT, RIGHT) to reveal hidden diagnostics.
 */
class SecretSequenceDetector(
    private val targetSequence: List<DpadDirection> = listOf(
        DpadDirection.UP,
        DpadDirection.DOWN,
        DpadDirection.LEFT,
        DpadDirection.RIGHT,
    ),
) {
    private var matchedCount = 0

    fun onInput(direction: DpadDirection): Boolean {
        if (targetSequence.isEmpty()) return true
        if (direction == targetSequence[matchedCount]) {
            matchedCount++
            if (matchedCount >= targetSequence.size) {
                matchedCount = 0
                return true
            }
            return false
        }
        matchedCount = if (direction == targetSequence[0]) 1 else 0
        return false
    }

    fun reset() {
        matchedCount = 0
    }
}
