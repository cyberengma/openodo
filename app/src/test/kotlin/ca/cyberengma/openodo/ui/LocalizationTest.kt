// SPDX-License-Identifier: GPL-3.0-only
package ca.cyberengma.openodo.ui

import android.content.Context
import android.content.res.Configuration
import ca.cyberengma.openodo.R
import ca.cyberengma.openodo.core.model.RecordCategory
import ca.cyberengma.openodo.core.model.RecordType
import ca.cyberengma.openodo.core.validation.ValidationErrorCode
import ca.cyberengma.openodo.core.validation.ValidationResult
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@Config(sdk = [35])
@RunWith(RobolectricTestRunner::class)
class LocalizationTest {
    private fun localized(language: String): Context {
        val base = RuntimeEnvironment.getApplication()
        val configuration = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }
        return base.createConfigurationContext(configuration)
    }

    @Test
    fun `english stays the default locale`() {
        assertEquals("Vehicles", localized("en").getString(R.string.nav_vehicles))
        assertEquals("Your garage is empty", localized("en").getString(R.string.empty_garage_title))
    }

    @Test
    fun `polish resources are served for pl locale`() {
        val pl = localized("pl")
        assertEquals("Pojazdy", pl.getString(R.string.nav_vehicles))
        assertEquals("Twój garaż jest pusty", pl.getString(R.string.empty_garage_title))
        assertEquals("Paragon", pl.getString(R.string.label_receipt))
    }

    @Test
    fun `polish plurals follow quantity rules`() {
        val res = localized("pl").resources
        assertEquals("Do terminu: 1 dzień", res.getQuantityString(R.plurals.days_left, 1, 1))
        assertEquals("Do terminu: 3 dni", res.getQuantityString(R.plurals.days_left, 3, 3))
        assertEquals("Do terminu: 5 dni", res.getQuantityString(R.plurals.days_left, 5, 5))
        assertEquals("Do terminu: 12 dni", res.getQuantityString(R.plurals.days_left, 12, 12))
        assertEquals("Do terminu: 22 dni", res.getQuantityString(R.plurals.days_left, 22, 22))
        assertEquals("2 tankowania", res.getQuantityString(R.plurals.import_fuel_count, 2, 2))
        assertEquals("5 tankowań", res.getQuantityString(R.plurals.import_fuel_count, 5, 5))
    }

    @Test
    fun `strings with two arguments keep both values`() {
        val pl = localized("pl")
        assertEquals("Dziennie: A • Na km: B", pl.getString(R.string.stats_by_day_by_km, "A", "B"))
        assertEquals("Dziennie: A", pl.getString(R.string.stats_by_day, "A"))
        assertEquals("Koszt: USD 12,50", pl.getString(R.string.item_cost, "USD", "12,50"))
    }

    @Test
    fun `default record type names are translated but custom names are kept`() {
        val pl = localized("pl")
        val builtIn = RecordType(category = RecordCategory.SERVICE, name = "oil change", isDefault = true)
        val custom = RecordType(category = RecordCategory.SERVICE, name = "My own type", isDefault = false)
        assertEquals("Wymiana oleju", pl.recordTypeName(builtIn))
        assertEquals("My own type", pl.recordTypeName(custom))
        assertEquals("oil change", localized("en").recordTypeName(builtIn))
    }

    @Test
    fun `validation codes map to localized messages`() {
        val pl = localized("pl")
        val negativeCost = ValidationResult.Error(listOf(ValidationErrorCode.NEGATIVE_COST), "cost must not be negative")
        assertEquals("Koszt nie może być ujemny", pl.validationMessage(negativeCost))
        assertEquals(
            "Sprawdź wprowadzone wartości",
            // unknown codes fall back to the generic message rather than the developer text
            pl.validationMessage(ValidationResult.Error(emptyList(), "invalid fuel entry")),
        )
    }

    @Test
    fun `every translated string is present in both locales`() {
        val pl = localized("pl")
        val en = localized("en")
        assertTrue(pl.getString(R.string.action_cancel).isNotBlank())
        assertTrue(en.getString(R.string.action_cancel).isNotBlank())
        // en and pl must differ for translated copy, not fall back silently
        listOf(
            R.string.nav_vehicles,
            R.string.empty_garage_title,
            R.string.settings_appearance,
            R.string.stats_total_cost,
            R.string.conv_economy,
            R.string.settings_converter,
        ).forEach { id ->
            assertTrue("same value for ${en.resources.getResourceEntryName(id)}", en.getString(id) != pl.getString(id))
        }
    }
}
