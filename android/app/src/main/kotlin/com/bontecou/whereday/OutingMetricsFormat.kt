package com.bontecou.whereday

import com.bontecou.whereday.domain.RouteMetrics
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

/** Pure presentation rules of the outing detail's metrics strip and speed chart, kept out of Compose so JVM tests can cover them. */
internal object OutingMetricsFormat {
    /** At or above this font scale the four figures wrap into two columns. */
    const val TWO_COLUMN_FONT_SCALE = 1.3f
    private const val METERS_PER_SECOND_TO_KMH = 3.6
    private const val METERS_PER_SECOND_TO_MPH = 2.23693629
    private const val METERS_TO_FEET = 3.28084

    fun columns(fontScale: Float): Int = if (fontScale >= TWO_COLUMN_FONT_SCALE) 2 else 4
    fun speedUnit(metric: Boolean) = if (metric) "km/h" else "mph"
    fun speedFactor(metric: Boolean) = if (metric) METERS_PER_SECOND_TO_KMH else METERS_PER_SECOND_TO_MPH

    /** Whole km/h or mph, e.g. "8 km/h". */
    fun speedText(metersPerSecond: Double, metric: Boolean, locale: Locale): String =
        "${NumberFormat.getIntegerInstance(locale).format((metersPerSecond * speedFactor(metric)).roundToLong())} ${speedUnit(metric)}"

    /** Signed whole meters or feet, e.g. "+12 m" or "+39 ft". */
    fun climbText(climbMeters: Double, metric: Boolean, locale: Locale): String =
        "+" + NumberFormat.getIntegerInstance(locale).format(Math.round(if (metric) climbMeters else climbMeters * METERS_TO_FEET)) + if (metric) " m" else " ft"

    /** The chart is drawn only with at least two speed samples. */
    fun showsChart(metrics: RouteMetrics?): Boolean = metrics != null && metrics.speedSamples.size >= 2

    /** The "top N" figure in km/h or mph, or null when there is no top speed. */
    fun topSpeed(metrics: RouteMetrics, metric: Boolean): Int? = metrics.topSpeedMetersPerSecond?.let { (it * speedFactor(metric)).roundToLong().toInt() }

    data class MovingTime(val hours: Int, val minutes: Int, val seconds: Int)
    fun movingTime(seconds: Double): MovingTime {
        val total = seconds.roundToLong().coerceAtLeast(0)
        return MovingTime((total / 3600).toInt(), ((total % 3600) / 60).toInt(), (total % 60).toInt())
    }
}
