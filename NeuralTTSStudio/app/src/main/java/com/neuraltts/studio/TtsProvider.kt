package com.neuraltts.studio

enum class TtsProvider(val title: String, val description: String) {
    GEMINI("Gemini TTS", "Google AI Studio · voz expresiva"),
    AZURE("Azure Speech F0", "Microsoft · 500.000 caracteres/mes en F0"),
    TASKAGI("TaskAGI HyperVoice", "API remota · minutos según plan")
}
