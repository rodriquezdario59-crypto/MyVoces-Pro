# Chatterbox Android — plan de integración para MyVoces Pro

## Estado
Prototipo de integración en una rama aislada. Gemini TTS y Azure Speech permanecen intactos. Chatterbox todavía NO está habilitado como motor de producción ni se anuncia como funcional en la interfaz.

## Objetivo
Añadir un tercer motor local, opcional y descargable, basado en Chatterbox Multilingual, con generación WAV y guardado mediante el flujo de descarga existente de MyVoces Pro.

## Base técnica investigada
- Adaptación Android de referencia: https://github.com/acul3/chatterbox-tts-android
- Modelo multilingüe de referencia: https://huggingface.co/ResembleAI/Chatterbox-Multilingual
- Modelos regionales de referencia: https://huggingface.co/ResembleAI/Chatterbox-Multilingual-es-es y https://huggingface.co/ResembleAI/Chatterbox-Multilingual-es-mx-latam
- Runtime propuesto: ExecuTorch Android (usar exactamente la versión y artefactos compatibles con la adaptación de referencia; no mezclar versiones arbitrariamente).

## Restricciones y decisiones de seguridad
1. No copiar ciegamente el repositorio upstream ni reemplazar archivos de la aplicación.
2. No descargar pesos de varios GB automáticamente. La descarga debe ser iniciada por el usuario, mostrar tamaño estimado, progreso, espacio requerido y permitir cancelar.
3. Descargar a almacenamiento privado de la aplicación, verificar longitud/hash cuando el proveedor publique checksum, y permitir borrar modelos desde la biblioteca.
4. No almacenar claves API ni secretos. El motor local no debe requerir claves.
5. No declarar compatibilidad ES-ES/ES-MX hasta verificar que los artefactos regionales están convertidos al formato exacto que consume la implementación Android. Los checkpoints Hugging Face de Python no son intercambiables automáticamente con paquetes ExecuTorch.
6. Mantener Gemini y Azure como rutas existentes; no cambiar el comportamiento de su síntesis ni de la exportación WAV.
7. No activar Chatterbox en el selector de producción hasta superar las pruebas de carga, generación, cancelación, recuperación ante falta de memoria y exportación.

## Fases de implementación
### Fase A — auditoría de upstream
- Registrar commit/tag upstream y licencia de código, runtime y pesos por separado.
- Identificar artefactos Android ya convertidos, ABI soportadas, dependencias exactas, memoria máxima y ruta de inferencia.
- Confirmar si el modelo multilingüe upstream produce español y qué voces/controles admite.
- Verificar por separado la disponibilidad de artefactos ES-ES y ES-MX compatibles con Android.

### Fase B — módulo aislado
- Crear ChatterboxEngine detrás de una interfaz LocalTtsEngine.
- Crear ChatterboxModelRepository para catálogo, descarga reanudable, validación, instalación y eliminación.
- Mantener modelos fuera del APK y fuera de la carpeta pública hasta que el usuario los exporte.
- Ejecutar inferencia en dispatcher de IO/Default, nunca en el hilo principal.
- Limitar concurrencia a una generación y liberar tensores/runtime tras cada tarea.

### Fase C — interfaz
- Añadir Chatterbox al selector solo cuando el módulo compile y tenga artefactos verificados.
- Añadir biblioteca de modelos con Español (general), Español (España) y Español (Latinoamérica) únicamente cuando estén disponibles.
- Mostrar claramente si el modelo está instalado, descargando o requiere conexión.
- Reutilizar el reproductor estable y el botón de guardar WAV existente.

### Fase D — validación en dispositivo
- Compilar debug y ejecutar pruebas instrumentadas.
- Probar texto corto y largo, cancelación, rotación/recreación de actividad, falta de espacio, descarga interrumpida y exportación WAV.
- Medir RAM pico, tiempo por minuto de audio, temperatura y cierres en Samsung Galaxy S10+ (Android 12).
- Si el dispositivo no soporta el modelo con estabilidad, mantener Chatterbox como experimental y no sustituir Gemini/Azure.

## Criterio de aceptación
No se considera integrado hasta que exista un APK compilado, se confirme que la inferencia local genera un WAV válido sin API, y el usuario pueda reproducirlo y guardarlo desde MyVoces Pro. La compatibilidad regional debe probarse con muestras reales antes de anunciarse.

## Nota de licencia
Revisar y documentar por separado la licencia del código Android de referencia, ExecuTorch, los pesos concretos y las voces/datasets asociados. No asumir que todas las variantes o pesos comparten la misma licencia.