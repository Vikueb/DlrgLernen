package de.vikueb.dlrglernen.domain.model

internal fun requireNotBlank(
    value: String,
    name: String,
) = require(value.isNotBlank()) { "$name must not be blank" }

internal fun requireNotBlankIfPresent(
    value: String?,
    name: String,
) = value?.let { requireNotBlank(it, name) }
