package app.rucksage.ai

/** Recommended AI models (GGUF, Apache-2.0, free to download without an account). */
data class ModelInfo(
    val id: String,
    val name: String,
    private val about: String,
    val url: String,
    val fileName: String,
    val sizeBytes: Long,
    val minRamGb: Int,
    // Extra file for image recognition (optional)
    val visionUrl: String? = null,
    val visionFile: String? = null,
    val visionBytes: Long = 0,
) {
    val description: String get() = app.rucksage.core.tr(about)
}

object Models {
    val recommended = listOf(
        ModelInfo(
            id = "gemma4-e2b",
            name = "Gemma 4 – E2B",
            about = "By Google, built for phones. Clearly the best answers of this selection, about as fast as Qwen 2B.",
            url = "https://huggingface.co/unsloth/gemma-4-E2B-it-GGUF/resolve/main/gemma-4-E2B-it-Q4_0.gguf",
            fileName = "gemma-4-E2B-it-Q4_0.gguf",
            sizeBytes = 3_040_000_000,
            minRamGb = 8,
            visionUrl = "https://huggingface.co/ggml-org/gemma-4-E2B-it-GGUF/resolve/main/mmproj-gemma-4-E2B-it-Q8_0.gguf",
            visionFile = "mmproj-gemma-4-E2B-it-Q8_0.gguf",
            visionBytes = 557_000_000,
        ),
        ModelInfo(
            id = "qwen35-0.8b",
            name = "Qwen 3.5 – 0.8B",
            about = "Very small and fast. For simple questions, especially with Wikipedia as a source.",
            url = "https://huggingface.co/unsloth/Qwen3.5-0.8B-GGUF/resolve/main/Qwen3.5-0.8B-Q4_0.gguf",
            fileName = "Qwen3.5-0.8B-Q4_0.gguf",
            sizeBytes = 510_000_000,
            minRamGb = 3,
        ),
        ModelInfo(
            id = "qwen35-2b",
            name = "Qwen 3.5 – 2B",
            about = "For phones with little memory. Better with Wikipedia as a source.",
            url = "https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/resolve/main/Qwen3.5-2B-Q4_0.gguf",
            fileName = "Qwen3.5-2B-Q4_0.gguf",
            sizeBytes = 1_210_000_000,
            minRamGb = 6,
        ),
        ModelInfo(
            id = "qwen35-4b",
            name = "Qwen 3.5 – 4B",
            about = "The smartest of this selection. Only for powerful phones, answers more slowly.",
            url = "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/main/Qwen3.5-4B-Q4_0.gguf",
            fileName = "Qwen3.5-4B-Q4_0.gguf",
            sizeBytes = 2_580_000_000,
            minRamGb = 8,
        ),
    )

    fun byFile(fileName: String) = recommended.firstOrNull { it.fileName == fileName }

    /** Which model is recommended for this phone. */
    fun recommendedId(ramGb: Double): String = if (ramGb + 0.5 >= 8) "gemma4-e2b" else "qwen35-2b"
}
