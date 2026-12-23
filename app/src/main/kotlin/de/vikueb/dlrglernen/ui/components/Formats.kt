package de.vikueb.dlrglernen.ui.components

import de.vikueb.dlrglernen.ai.ModelPricing
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Euros with two decimals and a comma, as "1,00". */
internal fun euros(cents: Long): String = "%d,%02d".format(cents / 100, cents % 100)

/** A whole number with German digit grouping, as "12.345". */
internal fun germanNumber(value: Long): String = NumberFormat.getIntegerInstance(Locale.GERMAN).format(value)

/** The month of the AI prices the estimates use, as "Dezember 2026". */
internal fun pricesAsOf(): String = ModelPricing.PRICES_AS_OF.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMAN))
