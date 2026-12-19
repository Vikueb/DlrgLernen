package de.vikueb.dlrglernen.domain.fsrs

/** The 21 FSRS-6 model weights w0..w20. */
@JvmInline
value class FsrsParameters(
    val weights: List<Double>,
) {
    init {
        require(weights.size == COUNT) { "FSRS-6 needs $COUNT parameters, got ${weights.size}" }
    }

    operator fun get(index: Int): Double = weights[index]

    companion object {
        private const val COUNT = 21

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
