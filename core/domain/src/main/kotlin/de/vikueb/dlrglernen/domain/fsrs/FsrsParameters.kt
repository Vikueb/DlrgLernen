package de.vikueb.dlrglernen.domain.fsrs

/** The 21 FSRS-6 model weights w0..w20, each within the bounds py-fsrs enforces. */
@JvmInline
value class FsrsParameters(
    val weights: List<Double>,
) {
    init {
        require(weights.size == BOUNDS.size) { "FSRS-6 needs ${BOUNDS.size} parameters, got ${weights.size}" }
        val outOfBounds = weights.indices.filterNot { weights[it] in BOUNDS[it] }
        require(outOfBounds.isEmpty()) { "FSRS parameters out of bounds at indices $outOfBounds" }
    }

    operator fun get(index: Int): Double = weights[index]

    companion object {
        private const val S_MIN = 0.001
        private const val S_MAX = 100.0

        /** `LOWER_BOUNDS_PARAMETERS`..`UPPER_BOUNDS_PARAMETERS` of py-fsrs. */
        private val BOUNDS =
            listOf(
                S_MIN..S_MAX,
                S_MIN..S_MAX,
                S_MIN..S_MAX,
                S_MIN..S_MAX,
                1.0..10.0,
                0.001..4.0,
                0.001..4.0,
                0.001..0.75,
                0.0..4.5,
                0.0..0.8,
                0.001..3.5,
                0.001..5.0,
                0.001..0.25,
                0.001..0.9,
                0.0..4.0,
                0.0..1.0,
                1.0..6.0,
                0.0..2.0,
                0.0..2.0,
                0.0..0.8,
                0.1..0.8,
            )

        /** Default parameters of py-fsrs / ts-fsrs (FSRS-6). */
        val DEFAULT =
            FsrsParameters(
                listOf(
                    0.212,
                    1.2931,
                    2.3065,
                    8.2956,
                    6.4133,
                    0.8334,
                    3.0194,
                    0.001,
                    1.8722,
                    0.1666,
                    0.796,
                    1.4835,
                    0.0614,
                    0.2629,
                    1.6483,
                    0.6014,
                    1.8729,
                    0.5425,
                    0.0912,
                    0.0658,
                    0.1542,
                ),
            )
    }
}
