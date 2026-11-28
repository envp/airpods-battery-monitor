package dev.podcharge.battery

import dev.podcharge.model.BatteryForecast
import dev.podcharge.model.ForecastTarget
import dev.podcharge.model.ReadingPrecision
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal data class BatteryProjection(
    val percent: Int? = null,
    val forecast: BatteryForecast? = null,
)

/**
 * A two-state filter for a single battery. Level is in percentage points and rate is in
 * percentage points per hour. Feed floor-quantized readings only for verified devices.
 */
internal class BatteryKalmanFilter(private val maxGapMillis: Long) {
    private var state: State? = null

    fun observe(
        percent: Int,
        precision: ReadingPrecision,
        charging: Boolean,
        observedElapsedMillis: Long,
    ): BatteryProjection {
        require(percent in 0..100)
        require(precision != ReadingPrecision.TEN_PERCENT || percent % 10 == 0)

        val previous = state
        val interval = LevelInterval.from(percent, precision)
        if (previous == null) return reset(percent, interval, precision, charging, observedElapsedMillis)
        val elapsed = observedElapsedMillis - previous.updatedAt
        if (elapsed <= 0) return previous.projection()
        val unexpectedDirection = if (charging) percent < previous.report else percent > previous.report
        if (previous.charging != charging || previous.precision != precision ||
            elapsed >= maxGapMillis || unexpectedDirection
        ) {
            return reset(percent, interval, precision, charging, observedElapsedMillis)
        }
        if (percent == previous.report && elapsed < REPEATED_READING_MILLIS) {
            return previous.projection()
        }

        val prediction = previous.predict(elapsed / MILLIS_PER_HOUR)
        val correction = if (interval.isPoint) prediction.correctPoint(interval.low)
            else prediction.correctInterval(interval)
        if (correction == null || !correction.isFinite()) {
            return reset(percent, interval, precision, charging, observedElapsedMillis)
        }
        val updated = previous.copy(
            estimate = correction,
            report = percent,
            interval = interval,
            updatedAt = observedElapsedMillis,
            changes = previous.changes + if (percent == previous.report) 0 else 1,
        )
        state = updated
        return updated.projection()
    }

    private fun reset(
        percent: Int,
        interval: LevelInterval,
        precision: ReadingPrecision,
        charging: Boolean,
        observedAt: Long,
    ): BatteryProjection {
        val width = interval.high - interval.low
        state = State(
            estimate = Estimate(
                level = (interval.low + interval.high) / 2,
                rate = 0.0,
                levelVariance = if (interval.isPoint) MEASUREMENT_VARIANCE else width * width / 12,
                covariance = 0.0,
                rateVariance = if (charging) 90.0 * 90.0 else 40.0 * 40.0,
            ),
            report = percent,
            interval = interval,
            precision = precision,
            charging = charging,
            startedAt = observedAt,
            updatedAt = observedAt,
            changes = 0,
        )
        return BatteryProjection()
    }

    private data class LevelInterval(val low: Double, val high: Double) {
        val isPoint get() = low == high

        companion object {
            fun from(percent: Int, precision: ReadingPrecision): LevelInterval {
                val low = percent.toDouble()
                val high = if (precision == ReadingPrecision.TEN_PERCENT) (low + 10).coerceAtMost(100.0)
                    else low
                return LevelInterval(low, high)
            }
        }
    }

    private data class Estimate(
        val level: Double,
        val rate: Double,
        val levelVariance: Double,
        val covariance: Double,
        val rateVariance: Double,
    ) {
        fun isFinite() = level.isFinite() && rate.isFinite() && levelVariance.isFinite() &&
            covariance.isFinite() && rateVariance.isFinite()

        fun correctPoint(value: Double): Estimate? {
            val innovationVariance = levelVariance + MEASUREMENT_VARIANCE
            val sigma = sqrt(innovationVariance)
            if (abs(value - level) > OUTLIER_SIGMAS * sigma) return null
            val innovation = value - level
            val levelGain = levelVariance / innovationVariance
            val rateGain = covariance / innovationVariance
            return Estimate(
                level = level + levelGain * innovation,
                rate = rate + rateGain * innovation,
                levelVariance = (1 - levelGain) * levelVariance,
                covariance = (1 - levelGain) * covariance,
                rateVariance = (rateVariance - rateGain * covariance).coerceAtLeast(0.0),
            )
        }

        fun correctInterval(interval: LevelInterval): Estimate? {
            val sigma = sqrt(levelVariance)
            val low = ((interval.low - level) / sigma).coerceAtLeast(-8.0)
            val high = ((interval.high - level) / sigma).coerceAtMost(8.0)
            if (high <= low || low > OUTLIER_SIGMAS || high < -OUTLIER_SIGMAS) return null
            val (mean, variance) = normalMoments(low, high)
            val gain = covariance / levelVariance
            val newLevelVariance = levelVariance * variance
            return Estimate(
                level = (level + sigma * mean).coerceIn(interval.low, interval.high),
                rate = rate + gain * sigma * mean,
                levelVariance = newLevelVariance,
                covariance = gain * newLevelVariance,
                rateVariance = (rateVariance + gain * gain * (newLevelVariance - levelVariance))
                    .coerceAtLeast(0.0),
            )
        }
    }

    private data class State(
        val estimate: Estimate,
        val report: Int,
        val interval: LevelInterval,
        val precision: ReadingPrecision,
        val charging: Boolean,
        val startedAt: Long,
        val updatedAt: Long,
        val changes: Int,
    ) {
        fun predict(hours: Double): Estimate {
            val (level, rate, variance, covariance, rateVariance) = estimate
            val rateNoise = if (charging) 36.0 else 9.0
            val hoursSquared = hours * hours
            return Estimate(
                level = level + rate * hours,
                rate = rate,
                levelVariance = variance + 2 * hours * covariance + hoursSquared * rateVariance +
                    rateNoise * hoursSquared * hours / 3 + 0.2 * hours,
                covariance = covariance + hours * rateVariance + rateNoise * hoursSquared / 2,
                rateVariance = rateVariance + rateNoise * hours,
            )
        }

        fun projection(): BatteryProjection {
            if (changes < 2 || updatedAt - startedAt < MIN_HISTORY_MILLIS) return BatteryProjection()
            val (level, rate, levelVariance, covariance, rateVariance) = estimate
            val levelForDisplay = if (precision == ReadingPrecision.TEN_PERCENT && !interval.isPoint &&
                levelVariance <= 6.25
            ) level.roundToInt().coerceIn(report, report + 9) else null
            val projection = BatteryProjection(percent = levelForDisplay)
            val signedRate = if (charging) rate else -rate
            if (signedRate <= 0.5 || signedRate <= 1.96 * sqrt(rateVariance)) return projection
            // A constant-rate fit is misleading inside the full-charge taper region.
            if ((charging && level >= 90) || (!charging && level <= 0)) return projection

            val remaining = if (charging) 100 - level else level
            val hours = remaining / signedRate
            if (hours <= 0 || hours > 24) return projection
            val levelDerivative = -1 / rate
            val rateDerivative = (if (charging) -remaining else remaining) / (rate * rate)
            val timeVariance = levelDerivative * levelDerivative * levelVariance +
                2 * levelDerivative * rateDerivative * covariance + rateDerivative * rateDerivative * rateVariance
            if (sqrt(timeVariance.coerceAtLeast(0.0)) > hours * 0.35) return projection

            val minutes = ((hours * 60 / 5).roundToInt() * 5).coerceAtLeast(5)
            val target = if (charging) ForecastTarget.FULL else ForecastTarget.EMPTY
            return projection.copy(forecast = BatteryForecast(minutes, target))
        }
    }

    private companion object {
        const val MILLIS_PER_HOUR = 3_600_000.0
        const val MIN_HISTORY_MILLIS = 2 * 60_000L
        const val REPEATED_READING_MILLIS = 60_000L
        const val MEASUREMENT_VARIANCE = 1.0
        const val OUTLIER_SIGMAS = 5.0

        // Integrate the first two moments of a standard normal on a bounded interval.
        // Scaling the density by its peak avoids cancellation when both bounds are in a tail.
        fun normalMoments(low: Double, high: Double): Pair<Double, Double> {
            val steps = 32
            val width = (high - low) / steps
            val mode = 0.0.coerceIn(low, high)
            var mass = 0.0
            var weighted = 0.0
            var weightedSquared = 0.0
            for (index in 0..steps) {
                val z = low + index * width
                val weight = when {
                    index == 0 || index == steps -> 1
                    index % 2 == 0 -> 2
                    else -> 4
                } * exp((mode * mode - z * z) / 2)
                mass += weight
                weighted += z * weight
                weightedSquared += z * z * weight
            }
            val mean = weighted / mass
            return mean to (weightedSquared / mass - mean * mean).coerceAtLeast(0.0)
        }
    }
}
