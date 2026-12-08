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

    // Expresiones originales de MyVoces Pro. Gemini recibe instrucciones de estilo;
    // los motores Android reciben ajustes estándar de tono y velocidad.
    val expressions = listOf(
        ExpressionStyle("Locutor", "Speak like a professional radio announcer: confident, projected, crisp articulation, and steady pacing.", 0.96f, 0.96f),
        ExpressionStyle("Narrador", "Use a clear, natural narrator voice with measured pacing and articulate delivery.", 1.00f, 0.94f),
        ExpressionStyle("Triste", "Speak with a subdued, sorrowful, gentle emotional tone and slower pacing.", 0.88f, 0.88f),
        ExpressionStyle("Entusiasta", "Speak with joyful energy, enthusiasm, warmth, and lively emphasis.", 1.10f, 1.08f),
        ExpressionStyle("Enfadado", "Use a forceful, intense, angry-sounding delivery with firm emphasis; do not shout.", 1.08f, 1.02f),
        ExpressionStyle("Narrador de cuentos", "Tell a story warmly and expressively, with dramatic cadence and natural pauses.", 0.98f, 0.90f),
        ExpressionStyle("Susurro", "Speak in a very soft, intimate whisper-like voice with gentle breathiness.", 0.92f, 0.92f)
    )
}

data class ExpressionStyle(
    val label: String,
    val promptInstruction: String,
    val pitch: Float,
    val speechRate: Float
)
