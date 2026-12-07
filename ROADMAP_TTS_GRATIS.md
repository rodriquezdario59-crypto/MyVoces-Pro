# MyVoces-Pro — Plan de evolución TTS gratuito

## Objetivo

Convertir MyVoces-Pro en una aplicación Android de lectura neuronal similar en funciones a NaturalReader, sin clonación de voz y sin suscripción obligatoria.

## Estado de la base actual

- Aplicación Android Kotlin + Jetpack Compose.
- Entrada de texto limitada actualmente a 8.000 caracteres.
- Catálogo actual de 20 voces configuradas para Gemini.
- Cinco estilos de narración.
- Generación remota mediante Gemini TTS y clave API introducida por el usuario.
- Reproducción de vista previa y exportación WAV.
- GitHub Actions compila el módulo Android ubicado en `NeuralTTSStudio/`.

## Arquitectura objetivo

### 1. Motor local principal: Kokoro

- Ejecutar síntesis en el teléfono, sin enviar el texto a un servidor.
- Descargar los recursos del modelo una sola vez y guardarlos en almacenamiento privado de la aplicación.
- Selección de voces españolas disponibles y pruebas de pronunciación.
- Dividir textos largos por frases y sintetizar por segmentos.
- Liberar recursos de memoria cuando termine la síntesis.
- Probar rendimiento real en Samsung Galaxy S10+ antes de fijar tamaños máximos.

**Importante sobre el archivo existente:** `model_quantized.onnx` (88,08 MB) se conserva. Ese archivo por sí solo no garantiza una instalación completa: el motor elegido puede necesitar embeddings de voces, configuración, vocabulario/tokenizador y frontend de fonemas compatibles. No volver a descargar ni borrar el archivo hasta comprobar compatibilidad.

### 2. Proveedores remotos opcionales

- Mantener Gemini como proveedor opcional, no como requisito.
- Añadir Azure Speech F0 como alternativa configurable, sujeto a su cuota y condiciones gratuitas vigentes.
- Evaluar Google Cloud TTS como otra integración opcional; requiere revisar la configuración de facturación.
- No incluir claves API dentro del código fuente ni del APK. Cada usuario introduce su propia clave en Ajustes.
- Mostrar proveedor activo, consumo/cuota conocida y errores de límite; nunca cambiar a un proveedor de pago silenciosamente.

### 3. Experiencia tipo NaturalReader

- Editor de texto con contador y pegado de textos extensos.
- Selector de motor, idioma y voz.
- Controles de velocidad y pausa.
- Estilos de narración cuando el motor los admita.
- Reproducir, pausar, reanudar y detener.
- Exportar WAV; MP3 solo cuando exista un codificador compatible integrado.
- Biblioteca local con nombre, fecha, duración, reproducción y eliminación de audios guardados por la aplicación.
- Mantener las lecturas privadas en el dispositivo.

## Fases de trabajo

1. Corregir y validar la compilación automática de Android.
2. Integrar un motor Kokoro Android compatible con los recursos del modelo.
3. Probar español, voces, texto largo, consumo de RAM y estabilidad en el S10+.
4. Incorporar la biblioteca de audios y controles de lectura.
5. Añadir proveedores remotos gratuitos opcionales con límites transparentes.
6. Ejecutar compilación, corregir errores y entregar APK instalable.

## Reglas del proyecto

- No implementar clonación de voz.
- No exigir pagos ni suscripciones para las funciones locales.
- No borrar los archivos/modelos ya descargados sin autorización.
- No publicar claves API en GitHub.
- No afirmar que una cuota gratuita es ilimitada o permanente.
- No declarar una función terminada hasta probarla en el dispositivo.


## Integración multiproveedor — rama feature/multi-provider-tts

Implementación añadida para validación:

- Gemini TTS: conserva el cliente existente y su catálogo de voces.
- Azure Speech F0: cliente REST regional, voces neuronales españolas y salida WAV PCM.
- Selector de proveedor en pantalla principal.
- Pantalla de conexiones para guardar las claves de Gemini y Azure en preferencias privadas de la app.
- Exportación local de WAV y MP3 según el motor.

Pendiente antes de declarar esta edición terminada:

- Compilación final de la rama y corrección de cualquier error.
- Pruebas reales con claves válidas de cada proveedor.
- Verificación de las cuotas disponibles en cada cuenta; la app no puede conocer el saldo exacto de cuota sin una API de consumo del proveedor.
- Integración directa del modelo Kokoro ONNX dentro de la aplicación. El motor Kokoro instalado en otra aplicación del teléfono todavía no está conectado a este APK.
- Prueba en Samsung Galaxy S10+ Android 12.


## Decisión de proveedores — 7 de diciembre de 2026

- TaskAGI HyperVoice se elimina del producto: el plan gratuito del usuario no incluye acceso API ni permite crear claves.
- Se conservan exclusivamente Gemini TTS y Azure Speech F0 como proveedores remotos configurables.
- No se guardan ni se publican claves API en el repositorio.
