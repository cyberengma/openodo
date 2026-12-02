// SPDX-License-Identifier: GPL-3.0-only
package ca.cyberengma.openodo.core.fuel

import ca.cyberengma.openodo.core.units.Millilitres
import ca.cyberengma.openodo.core.units.VolumeUnit
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FuelEconomyConversionTest {
    @Test
    fun `litres per hundred kilometres to kilometres per litre`() =
        assertEquals(BigDecimal("12.500"), FuelEconomyConversion.convert(BigDecimal("8"), FuelEconomyUnit.LITRES_PER_100_KM, FuelEconomyUnit.KM_PER_LITRE))

    @Test
    fun `litres per hundred kilometres to us mpg`() =
        assertEquals(BigDecimal("29.402"), FuelEconomyConversion.convert(BigDecimal("8"), FuelEconomyUnit.LITRES_PER_100_KM, FuelEconomyUnit.MPG_US))

    @Test
    fun `litres per hundred kilometres to uk mpg`() =
        assertEquals(BigDecimal("35.310"), FuelEconomyConversion.convert(BigDecimal("8"), FuelEconomyUnit.LITRES_PER_100_KM, FuelEconomyUnit.MPG_UK))

    @Test
    fun `uk mpg to litres per hundred kilometres`() =
        assertEquals(BigDecimal("5.650"), FuelEconomyConversion.convert(BigDecimal("50"), FuelEconomyUnit.MPG_UK, FuelEconomyUnit.LITRES_PER_100_KM))

    @Test
    fun `round trip through uk mpg keeps the value`() {
        val mpg = FuelEconomyConversion.convert(BigDecimal("5.5"), FuelEconomyUnit.LITRES_PER_100_KM, FuelEconomyUnit.MPG_UK, 6)!!
        val back = FuelEconomyConversion.convert(mpg, FuelEconomyUnit.MPG_UK, FuelEconomyUnit.LITRES_PER_100_KM, 6)!!
        assertEquals(0, back.compareTo(BigDecimal("5.500000")))
    }

    @Test
    fun `non positive values have no economy equivalent`() {
        assertNull(FuelEconomyConversion.convert(BigDecimal.ZERO, FuelEconomyUnit.LITRES_PER_100_KM, FuelEconomyUnit.MPG_US))
        assertNull(FuelEconomyConversion.convert(BigDecimal("-2"), FuelEconomyUnit.KM_PER_LITRE, FuelEconomyUnit.MPG_US))
    }

    @Test
    fun `millilitres convert from any display unit`() {
        assertEquals(5_000L, Millilitres.of(BigDecimal("5"), VolumeUnit.LITRES).value)
        assertEquals(3_785L, Millilitres.of(BigDecimal("1"), VolumeUnit.US_GALLONS).value)
        assertEquals(4_546L, Millilitres.of(BigDecimal("1"), VolumeUnit.UK_GALLONS).value)
        assertEquals(250L, Millilitres.of(BigDecimal("250"), VolumeUnit.MILLILITRES).value)
        assertEquals(BigDecimal("1.000"), Millilitres.of(BigDecimal("1"), VolumeUnit.UK_GALLONS).to(VolumeUnit.UK_GALLONS))
    }
}
