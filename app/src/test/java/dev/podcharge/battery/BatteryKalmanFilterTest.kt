package dev.podcharge.battery

import dev.podcharge.model.ForecastTarget
import dev.podcharge.model.ReadingPrecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryKalmanFilterTest {
    @Test
    fun doesNotInferAStableRateFromDuplicateBuckets() {
        val filter = newFilter()
        repeat(31) { minute ->
            val result = filter.observe(80, ReadingPrecision.TEN_PERCENT, false, minute * MINUTE)
            assertEquals(BatteryProjection(), result)
        }
    }

    @Test
    fun forecastsDischargeAfterMultipleVerifiedBucketChanges() {
        val filter = newFilter()
        val result = feed(filter, start = 93, rate = -60, minutes = 25)
        assertEquals(ForecastTarget.EMPTY, result.forecast?.target)
        assertTrue(checkNotNull(result.forecast).minutes in 50..85)
        assertTrue(checkNotNull(result.percent) in 60..69)
    }

    @Test
    fun forecastsChargeAndSuppressesEtaInTheTaperRegion() {
        val filter = newFilter()
        val result = feed(filter, start = 41, rate = 90, minutes = 24)
        assertEquals(ForecastTarget.FULL, result.forecast?.target)
        assertTrue(checkNotNull(result.forecast).minutes in 10..25)
        val taper = feed(filter, start = 41, rate = 90, minutes = 34)
        assertNull(taper.forecast)
    }

    @Test
    fun chargeModeChangeAndObservationGapResetConfidence() {
        val filter = newFilter()
        feed(filter, start = 93, rate = -60, minutes = 25)
        val recharging = filter.observe(60, ReadingPrecision.TEN_PERCENT, true, 26 * MINUTE)
        assertEquals(BatteryProjection(), recharging)
        val gap = filter.observe(90, ReadingPrecision.TEN_PERCENT, true, 49 * MINUTE)
        assertEquals(BatteryProjection(), gap)
    }

    @Test
    fun exactReadingsCanDriveForecastWithoutASecondPercentage() {
        val result = feed(
            newFilter(), start = 89, rate = -60, minutes = 12, precision = ReadingPrecision.ONE_PERCENT,
        )
        assertEquals(ForecastTarget.EMPTY, result.forecast?.target)
        assertNull(result.percent)
    }

    private fun feed(
        filter: BatteryKalmanFilter,
        start: Int,
        rate: Int,
        minutes: Int,
        precision: ReadingPrecision = ReadingPrecision.TEN_PERCENT,
    ): BatteryProjection {
        var result = BatteryProjection()
        for (minute in 0..minutes) {
            val actual = (start + rate / 60.0 * minute).toInt().coerceIn(0, 100)
            val reported = if (precision == ReadingPrecision.TEN_PERCENT) actual / 10 * 10 else actual
            result = filter.observe(reported, precision, rate > 0, minute * MINUTE)
        }
        return result
    }

    private companion object {
        const val MINUTE = 60_000L
        fun newFilter() = BatteryKalmanFilter(3 * MINUTE)
    }
}
