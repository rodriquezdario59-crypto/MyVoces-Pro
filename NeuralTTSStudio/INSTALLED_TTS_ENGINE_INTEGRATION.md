# Installed Android TTS integration

## Providers
- VoxSherpa TTS
- NekoSpeak
- Pocket TTS
- Voz de Zueira
- Gemini TTS remains the remote optional provider.

## Implementation
`InstalledTtsBridge` discovers Android TTS services through `TextToSpeech.engines`, lists Spanish voices exposed by each engine, and synthesizes text to temporary WAV files through `synthesizeToFile`.
Text is split into bounded chunks. The existing WAV merge and Downloads export path is reused.

## Important validation
Android can only connect to apps that expose a compatible `android.intent.action.TTS_SERVICE`. Provider names and package IDs differ between releases, so the Samsung device must be checked for exact labels. Engines that do not expose a compatible service cannot be driven through the public Android TTS API.

Before release, test each installed provider separately on the Samsung Galaxy S10+ running Android 12: detection, Spanish voice list, short/long synthesis, WAV header/codec, playback, export, app backgrounding, and memory use.

Azure Speech was removed from the app configuration and client. No ElevenLabs integration was added.