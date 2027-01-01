package de.vikueb.dlrglernen.domain.update

/** A release `major.minor.patch`: tagged `v0.4.0` on GitHub, named `0.3.0` by the app. */
data class ReleaseVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<ReleaseVersion> {
    override fun compareTo(other: ReleaseVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString() = "$major.$minor.$patch"

    /** The release on the project's GitHub page; the user downloads and installs it from there. */
    val releasePage: String get() = "$RELEASES_PAGE/tag/v$this"

    companion object {
        /** All releases, the newest first. (`/latest` leaves out pre-releases, so it can be missing.) */
        const val RELEASES_PAGE = "https://github.com/Vikueb/DlrgLernen/releases"

        // ASCII digits only, at most four per part: a tag is untrusted text.
        private val PATTERN = Regex("v?([0-9]{1,4})\\.([0-9]{1,4})\\.([0-9]{1,4})")

        /** `v1.2.3` or `1.2.3`; anything else (pre-release suffixes, other text) is no release. */
        fun parse(text: String): ReleaseVersion? =
            PATTERN.matchEntire(text)?.destructured?.let { (major, minor, patch) ->
                ReleaseVersion(major.toInt(), minor.toInt(), patch.toInt())
            }
    }
}
