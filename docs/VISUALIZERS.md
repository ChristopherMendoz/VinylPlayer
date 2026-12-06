# Visualizadores de audio

Dos visualizadores independientes, activables en **Ajustes → Apariencia y personalización → Reproductor**:
`Waveform en barra de progreso` (`waveform_progress`) y `Ondas de frecuencia del vinilo` (`vinyl_waves`). Ambos están activados por defecto y se guardan por separado en las preferencias de ajustes; «Restaurar apariencia» los devuelve a su valor por defecto. Con los dos apagados la pantalla es la original (Slider de Material, vinilo a todo el ancho) y no se hace ningún análisis.

## Captura de audio (compartida)

`player/AudioSpectrum.kt`: un `TeeAudioProcessor` en el `DefaultAudioSink` del ExoPlayer del servicio (`SpectrumRenderersFactory`) ve el PCM que se envía al altavoz sin modificarlo. Cada ~33 ms hace una FFT de 1024 puntos y la agrupa en 44 bandas logarítmicas (40 Hz–16 kHz), en decibelios. Guarda los resultados con su hora; la interfaz pide el que está sonando (retardo fijo de 160 ms, a ajustar en un dispositivo).

Se eligió esto en lugar de `android.media.audiofx.Visualizer` porque `Visualizer` exige el permiso `RECORD_AUDIO` (permiso de grabación que la app no pide ni necesita para nada más) y depende del `audioSessionId`. El procesador no necesita ningún permiso, no interfiere con el ecualizador (que actúa después, sobre la sesión) y analiza exactamente lo que decodifica el reproductor. Limitación: si ExoPlayer usara salida en túnel o *offload* el audio no pasaría por el procesador; la app no los activa.

`ui/SmoothedSpectrum.kt`: una sola instancia por pantalla suaviza las bandas por fotograma (sube en 40 ms, baja en 140 ms) y las comparten los dos visualizadores. Solo analiza mientras algún visualizador esté activado **y** suene música (`AudioSpectrum.acquire/release`). En pausa conserva la última forma; al cambiar de canción vuelve a un perfil de reposo fijo (no aleatorio), que también es el respaldo si no llegan datos.

## Visualizadores

- `ui/SpectrumSeekBar.kt`: barras doradas hasta la posición, gris oscuro después, y una línea fina en la posición. La posición viene solo de `progress` (ExoPlayer); toque y arrastre llaman a `onSeek(fracción)` como el Slider anterior.
- `ui/VinylSideWaves.kt`: 13 filas a cada lado de la etiqueta central, dibujadas sobre los anillos de surcos del propio disco (la parte que no gira), entre la etiqueta y el borde, y bajo el brazo. Crecen hacia el borde; graves en la fila central, agudos arriba y abajo, simétrico. Cada fila es un carril oscurecido con una ventana recortada cuya longitud sigue la música: por la ventana se ve la portada con sus colores reales. El disco conserva su tamaño.

No probado en un dispositivo: sincronía audio-imagen, fluidez en equipos modestos y la apariencia con distintas músicas.
