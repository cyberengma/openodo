// SPDX-License-Identifier: GPL-3.0-only
package ca.cyberengma.openodo.core.fuel

import java.math.BigDecimal
import java.math.RoundingMode

/** Fuel economy representations used by the converter. */
enum class FuelEconomyUnit {
    LITRES_PER_100_KM,
    KM_PER_LITRE,
    MPG_US,
    MPG_UK,
}

/**
 * Converts between fuel economy units through the canonical millilitres per
 * 100 km value, so a converted figure can be converted back without drift.
 * Returns null for values that are not positive (zero consumption has no
 * finite km/L or MPG equivalent).
 */
object FuelEconomyConversion {
    private val US_MPG_FACTOR = BigDecimal("235.214583")
    private val UK_MPG_FACTOR = BigDecimal("282.481054")
    private val THOUSAND = BigDecimal(1_000)
    private val HUNDRED_THOUSAND = BigDecimal(100_000)
    private const val WORKING_SCALE = 12

    fun convert(value: BigDecimal, from: FuelEconomyUnit, to: FuelEconomyUnit, scale: Int = 3): BigDecimal? {
        require(scale >= 0) { "scale must not be negative" }
        if (value.signum() <= 0) return null
        val millilitresPer100Km = toMillilitresPer100Km(value, from)
        if (millilitresPer100Km.signum() <= 0) return null
        val litresPer100Km = millilitresPer100Km.divide(THOUSAND, WORKING_SCALE, RoundingMode.HALF_EVEN)
        return when (to) {
            FuelEconomyUnit.LITRES_PER_100_KM ->
                millilitresPer100Km.divide(THOUSAND, scale, RoundingMode.HALF_EVEN)
            FuelEconomyUnit.KM_PER_LITRE ->
                HUNDRED_THOUSAND.divide(millilitresPer100Km, scale, RoundingMode.HALF_EVEN)
            FuelEconomyUnit.MPG_US ->
                US_MPG_FACTOR.divide(litresPer100Km, scale, RoundingMode.HALF_EVEN)
            FuelEconomyUnit.MPG_UK ->
                UK_MPG_FACTOR.divide(litresPer100Km, scale, RoundingMode.HALF_EVEN)
        }
    }

    private fun toMillilitresPer100Km(value: BigDecimal, unit: FuelEconomyUnit): BigDecimal = when (unit) {
        FuelEconomyUnit.LITRES_PER_100_KM -> value.multiply(THOUSAND)
        FuelEconomyUnit.KM_PER_LITRE -> HUNDRED_THOUSAND.divide(value, WORKING_SCALE, RoundingMode.HALF_EVEN)
        // MPG is miles per gallon, so the gallon size picks the factor: UK gallons are larger.
        FuelEconomyUnit.MPG_US -> US_MPG_FACTOR.divide(value, WORKING_SCALE, RoundingMode.HALF_EVEN).multiply(THOUSAND)
        FuelEconomyUnit.MPG_UK -> UK_MPG_FACTOR.divide(value, WORKING_SCALE, RoundingMode.HALF_EVEN).multiply(THOUSAND)
    }
}
