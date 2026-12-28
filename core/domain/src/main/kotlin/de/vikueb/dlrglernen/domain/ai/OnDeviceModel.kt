package de.vikueb.dlrglernen.domain.ai

/**
 * The Gemma models [AiProvider.ON_DEVICE] can download (docs/design/phase9-on-device.md §1): from Hugging Face,
 * pinned to a revision and checked against [sha256] before use. [minMemoryBytes] is the reported memory a device
 * needs (measured peak: E4B 4.2 GB, E2B 3.2 GB). Stored by [name].
 */
enum class OnDeviceModel(
    val displayName: String,
    val fileName: String,
    val url: String,
    val sha256: String,
    val bytes: Long,
    val minMemoryBytes: Long,
) {
    /** The default: clearly better answers, about half as fast. */
    E4B(
        displayName = "Gemma 4 E4B",
        fileName = "gemma-4-E4B-it.litertlm",
        url = "$HUGGING_FACE/gemma-4-E4B-it-litert-lm/resolve/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e/gemma-4-E4B-it.litertlm",
        sha256 = "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d",
        bytes = 3_486_040_064L,
        minMemoryBytes = 7L * GIB,
    ),

    /** The fallback for devices with less memory, or by choice: faster, smaller, more mistakes. */
    E2B(
        displayName = "Gemma 4 E2B",
        fileName = "gemma-4-E2B-it.litertlm",
        url = "$HUGGING_FACE/gemma-4-E2B-it-litert-lm/resolve/c6a1202a829ddd234650c1adaebfa7215c935c8b/gemma-4-E2B-it.litertlm",
        sha256 = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
        bytes = 2_481_831_936L,
        minMemoryBytes = 5L * GIB,
    ),
    ;

    /** The next smaller model, or null for the smallest. */
    val smaller: OnDeviceModel? get() = entries.getOrNull(ordinal + 1)

    companion object {
        /** The largest model the device can run, or null if it has [runtimeAvailable] false or too little memory. */
        fun forDevice(
            totalMemoryBytes: Long,
            runtimeAvailable: Boolean,
        ): OnDeviceModel? = if (runtimeAvailable) entries.firstOrNull { totalMemoryBytes >= it.minMemoryBytes } else null

        fun fromStored(stored: String?): OnDeviceModel? = entries.firstOrNull { it.name == stored }
    }
}

private const val GIB = 1L shl 30
private const val HUGGING_FACE = "https://huggingface.co/litert-community"
