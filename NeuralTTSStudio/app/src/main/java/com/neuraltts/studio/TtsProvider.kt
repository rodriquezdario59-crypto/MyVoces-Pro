package com.neuraltts.studio

enum class TtsProvider(val title: String, val description: String, val installedEngineLabel: String? = null) {
    VOX_SHERPA("VoxSherpa TTS", "Motor instalado en Android · voz local", "VoxSherpa"),
    NEKOSPEAK("NekoSpeak", "Motor instalado en Android · voz local", "NekoSpeak"),
    POCKET_TTS("Pocket TTS", "Motor instalado en Android · voz local", "Pocket TTS"),
    ZUEIRA("Voz de Zueira", "Abrir aplicación externa; no expone un motor TTS Android propio"),
    GEMINI("Gemini TTS", "Google AI Studio · voz expresiva")
}