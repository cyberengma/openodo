// SPDX-License-Identifier: GPL-3.0-only
package ca.cyberengma.openodo.ui

import android.content.Context
import androidx.annotation.StringRes
import ca.cyberengma.openodo.R
import ca.cyberengma.openodo.core.model.RecordType
import ca.cyberengma.openodo.core.validation.ValidationErrorCode
import ca.cyberengma.openodo.core.validation.ValidationResult

/**
 * Default record types are stored under English keys (see DefaultRecordTypes).
 * Only the display is localized; stored names and exports stay unchanged.
 * Custom types keep the name typed by the user.
 */
internal fun Context.recordTypeName(type: RecordType): String {
    if (!type.isDefault) return type.name
    val res = defaultRecordTypeNameRes(type.name) ?: return type.name
    return getString(res)
}

@StringRes
internal fun defaultRecordTypeNameRes(name: String): Int? = when (name) {
    "oil change" -> R.string.type_oil_change
    "oil filter" -> R.string.type_oil_filter
    "air filter" -> R.string.type_air_filter
    "cabin filter" -> R.string.type_cabin_filter
    "brake pads" -> R.string.type_brake_pads
    "brake fluid" -> R.string.type_brake_fluid
    "tire rotation" -> R.string.type_tire_rotation
    "wheel alignment" -> R.string.type_wheel_alignment
    "coolant" -> R.string.type_coolant
    "spark plugs" -> R.string.type_spark_plugs
    "transmission fluid" -> R.string.type_transmission_fluid
    "timing belt" -> R.string.type_timing_belt
    "battery" -> R.string.type_battery
    "general inspection" -> R.string.type_general_inspection
    "engine" -> R.string.type_engine
    "transmission" -> R.string.type_transmission
    "electrical" -> R.string.type_electrical
    "body" -> R.string.type_body
    "suspension" -> R.string.type_suspension
    "exhaust" -> R.string.type_exhaust
    "cooling" -> R.string.type_cooling
    "other" -> R.string.type_other
    "wheels & tires" -> R.string.type_wheels_tires
    "brakes" -> R.string.type_brakes
    "audio" -> R.string.type_audio
    "lighting" -> R.string.type_lighting
    "body kit" -> R.string.type_body_kit
    "performance" -> R.string.type_performance
    "insurance" -> R.string.type_insurance
    "registration" -> R.string.type_registration
    "inspection fee" -> R.string.type_inspection_fee
    "parking" -> R.string.type_parking
    "tolls" -> R.string.type_tolls
    "fine" -> R.string.type_fine
    "wash" -> R.string.type_wash
    "accessories" -> R.string.type_accessories
    else -> null
}

@StringRes
internal fun ValidationErrorCode.messageRes(): Int = when (this) {
    ValidationErrorCode.MISSING_MEASUREMENT -> R.string.validation_missing_measurement
    ValidationErrorCode.BOTH_MEASUREMENTS -> R.string.validation_both_measurements
    ValidationErrorCode.NON_POSITIVE_MEASUREMENT -> R.string.validation_non_positive_measurement
    ValidationErrorCode.NEGATIVE_COST -> R.string.validation_negative_cost
    ValidationErrorCode.NO_LINE_ITEMS -> R.string.validation_no_line_items
    ValidationErrorCode.FUTURE_DATE -> R.string.validation_future_date
    ValidationErrorCode.NO_INTERVAL -> R.string.validation_no_interval
    ValidationErrorCode.NON_POSITIVE_INTERVAL -> R.string.validation_non_positive_interval
    ValidationErrorCode.NEGATIVE_DISTANCE -> R.string.validation_negative_distance
    ValidationErrorCode.ODOMETER_DECREASED -> R.string.validation_odometer_decreased
}

/** Shows a localized message for the first validation code; the core message is developer text. */
internal fun Context.validationMessage(error: ValidationResult.Error): String =
    getString(error.codes.firstOrNull()?.messageRes() ?: R.string.validation_generic)
