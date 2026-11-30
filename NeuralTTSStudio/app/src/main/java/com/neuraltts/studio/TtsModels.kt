package com.neuraltts.studio

data class NeuralVoice(
    val id: String,
    val displayName: String,
    val gender: String,
    val description: String
)

data class NarratorStyle(
    val label: String,
    val promptInstruction: String
)

object TtsCatalog {
    // 20 Studio-grade Gemini Neural Voices (10 Female, 10 Male)
    val voices = listOf(
        // Female
        NeuralVoice("Zephyr", "Zephyr", "Female", "Bright & Clear"),
        NeuralVoice("Kore", "Kore", "Female", "Firm & Confident"),
        NeuralVoice("Leda", "Leda", "Female", "Youthful & Energetic"),
        NeuralVoice("Aoede", "Aoede", "Female", "Breezy & Natural"),
        NeuralVoice("Callirrhoe", "Callirrhoe", "Female", "Easy-going & Warm"),
        NeuralVoice("Autonoe", "Autonoe", "Female", "Bright & Expressive"),
        NeuralVoice("Despina", "Despina", "Female", "Smooth & Polished"),
        NeuralVoice("Erinome", "Erinome", "Female", "Clear & Articulate"),
        NeuralVoice("Gacrux", "Gacrux", "Female", "Mature & Steady"),
        NeuralVoice("Sulafat", "Sulafat", "Female", "Warm & Inviting"),

        // Male
        NeuralVoice("Puck", "Puck", "Male", "Upbeat & Lively"),
        NeuralVoice("Charon", "Charon", "Male", "Informative & Deep"),
        NeuralVoice("Fenrir", "Fenrir", "Male", "Excitable & Dynamic"),
        NeuralVoice("Orus", "Orus", "Male", "Firm & Authoritative"),
        NeuralVoice("Enceladus", "Enceladus", "Male", "Breathy & Intimate"),
        NeuralVoice("Iapetus", "Iapetus", "Male", "Clear & Balanced"),
        NeuralVoice("Umbriel", "Umbriel", "Male", "Easy-going & Calm"),
        NeuralVoice("Algieba", "Algieba", "Male", "Smooth & Resonant"),
        NeuralVoice("Algenib", "Algenib", "Male", "Gravelly & Dramatic"),
        NeuralVoice("Rasalgethi", "Rasalgethi", "Male", "Broadcast & Crisp")
    )

    val styles = listOf(
        NarratorStyle(
            label = "Announcer",
            promptInstruction = "Speak like a crisp, confident professional radio and TV announcer with clear projection and steady pacing."
        ),
        NarratorStyle(
            label = "Story announcer",
            promptInstruction = "Narrate like an engaging audiobook storyteller with warm cadence, vivid expression, and natural dramatic pauses."
        ),
        NarratorStyle(
            label = "Whisper",
            promptInstruction = "Speak in a soft, intimate, quiet whisper with breathy closeness."
        ),
        NarratorStyle(
            label = "Alegre",
            promptInstruction = "Speak in a cheerful, upbeat, joyful, and enthusiastic tone."
        ),
        NarratorStyle(
            label = "Dramático",
            promptInstruction = "Speak in an intense, dramatic, theatrical, and deeply emotional tone."
        )
    )
}