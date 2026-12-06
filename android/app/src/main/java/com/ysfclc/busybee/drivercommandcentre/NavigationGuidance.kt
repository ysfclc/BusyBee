package com.ysfclc.busybee.drivercommandcentre

/**
 * One announcement per approach band, then the next manoeuvre only after
 * the current turn has actually been passed. This keeps GPS ticks from
 * advancing through every nearby instruction at once.
 */
internal object NavigationGuidance {
    fun initialStepIndex(steps: List<RouteStep>, progressMeters: Double): Int {
        require(progressMeters.isFinite())
        if (steps.isEmpty()) return 0
        return steps.indexOfFirst {
            it.type != "depart" && it.type != "arrive" &&
                it.distanceAlongRouteMeters >= progressMeters - 40.0
        }.let { if (it < 0) steps.lastIndex else it }
    }

    /**
     * Skip leg boundary markers as well as manoeuvres already passed. Multi-leg
     * OSRM routes contain an arrive/depart pair at each personal waypoint.
     */
    fun advanceStepIndex(steps: List<RouteStep>, currentIndex: Int, progressMeters: Double): Int {
        require(progressMeters.isFinite())
        if (steps.isEmpty()) return 0
        var index = currentIndex.coerceIn(0, steps.lastIndex)
        while (index < steps.lastIndex) {
            val step = steps[index]
            if (step.type == "depart" || step.type == "arrive" ||
                step.distanceAlongRouteMeters - progressMeters <= -40.0
            ) index++ else break
        }
        return index
    }

    fun monotonicProgress(previousMeters: Double, candidateMeters: Double): Double {
        require(previousMeters.isFinite() && candidateMeters.isFinite())
        return maxOf(previousMeters.coerceAtLeast(0.0), candidateMeters.coerceAtLeast(0.0))
    }

    fun nextAnnouncementStage(distanceMeters: Double, currentStage: Int): Int {
        require(distanceMeters.isFinite())
        require(currentStage in 0..3)
        return when {
            distanceMeters <= 35.0 && currentStage < 3 -> 3
            distanceMeters <= 120.0 && currentStage < 2 -> 2
            distanceMeters <= 450.0 && currentStage < 1 -> 1
            else -> currentStage
        }
    }

    fun announcement(distanceMeters: Double, instruction: String, stage: Int): String {
        require(distanceMeters.isFinite())
        require(stage in 1..3)
        val cleanInstruction = instruction.trim().ifBlank { "Continue along the highlighted route." }
        val spokenInstruction = cleanInstruction.replaceFirstChar { it.lowercase() }
        return if (stage == 3) {
            "Now, $spokenInstruction"
        } else {
            "In ${distanceMeters.toInt().coerceAtLeast(0)} metres, $spokenInstruction"
        }
    }
}
