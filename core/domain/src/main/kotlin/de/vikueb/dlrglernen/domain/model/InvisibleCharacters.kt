package de.vikueb.dlrglernen.domain.model

/**
 * Characters that show nothing themselves but can hide text or change how it is displayed: control characters
 * except line feed and tab (Unicode category Cc), and format characters (Cf: bidi controls, zero-width and tag
 * characters, soft hyphen). Text crossing the AI boundary has them removed (`UntrustedText`); deck text rejects them
 * ([TextField]), apart from the few that authored text legitimately contains.
 */
object InvisibleCharacters {
    val pattern = Regex("[\\p{Cc}&&[^\\n\\t]]|\\p{Cf}")
}
