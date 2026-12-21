package de.vikueb.dlrglernen.domain.model

/** Kinds of invalid input, so the UI can explain each in its own language (messages stay English details). */
enum class ValidationCode {
    NOT_JSON,
    TOO_LARGE,
    UNSUPPORTED_VERSION,
    REQUIRED,
    WRONG_TYPE,
    BLANK,
    TOO_LONG,
    INVALID_CHARACTERS,
    INVALID_ID,
    UNKNOWN_FIELD,
    NOT_ALLOWED_FOR_TYPE,
    NOT_ONE_OF,
    TOO_MANY,
    TOO_FEW,
    INVALID_INDEX,
    DUPLICATE_INDEX,
    DUPLICATE_ID,
    DUPLICATE_QUESTION,
    INVALID_LINK,
}

/** Why a value is not acceptable: [code] for the UI, [message] a fixed English text that never echoes the value. */
data class Violation(
    val code: ValidationCode,
    val message: String,
)
