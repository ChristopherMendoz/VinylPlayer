# Ecualizador

## Qué fallaba (auditoría)

`PlaybackService` creaba `Equalizer(0, player.audioSessionId)` una sola vez en `onCreate` y no volvía a mirar:

- No escuchaba `onAudioSessionIdChanged`: si ExoPlayer cambia de sesión (túnel, reconstrucción del `AudioTrack`) el efecto se quedaba en una sesión que ya no emite audio, y la interfaz seguía moviendo valores.
- No comprobaba que la sesión fuese válida (`C.AUDIO_SESSION_ID_UNSET`, 0 = mezcla global, sin efecto en Android moderno).
- `runCatching { ... }.getOrNull()` ocultaba cualquier fallo, sin registro.
- La pantalla suponía 5 bandas, frecuencias fijas (60 Hz … 14 kHz) y un rango fijo de ±10 dB; no consultaba al dispositivo.
- Los preajustes eran solo tres tablas de la interfaz; no existía el interruptor dentro del ecualizador.

No se pudo comprobar cuál de estas causas era la que afectaba a un dispositivo concreto: hace falta probarlo en el teléfono.

## Arquitectura

`EqualizerController` (objeto, `player/`) es el único dueño del `Equalizer`. `PlaybackService` lo enlaza al ExoPlayer que emite el audio (`bind`) y lo libera al destruirse (`unbind`). Nada depende de la pantalla.

- Sesión: toma `player.audioSessionId` al enlazar, vuelve a asociarse en `onAudioSessionIdChanged` y se reconcilia con el reproductor en cada `STATE_READY`. Una sola instancia: antes de crear otra se libera la anterior.
- Bandas, frecuencias centrales, rango y preajustes de hardware se leen del efecto.
- Cada deslizador llama a `setBandLevel` sobre el efecto vivo; nada se reconstruye.
- Interruptor: `setEnabled` real; se conservan los niveles al desactivar. Si el dispositivo lo rechaza, la interfaz muestra el estado real.
- Preajustes: los de VinylPlayer (Plano, Bajos, Agudos, Vocal, Rock, Pop, Clásica, Jazz) se definen sobre 5 frecuencias de referencia y se interpolan por octavas a las bandas reales del dispositivo; los de hardware se listan con «(dispositivo)» y se aplican con `usePreset`. Tocar una banda pasa a «Personalizado» salvo que coincida exactamente con un preajuste.
- Persistencia (`vinylplayer_settings`): `eq_enabled`, `eq_band_N` (milibelios, compatible con lo guardado), `eq_band_count`, `eq_preset`, `eq_supported`. Si el número de bandas cambia, los niveles guardados se reparten sobre las nuevas.
- Errores: se registran con la etiqueta `VinylEqualizer`; si el dispositivo no admite el efecto, la pantalla lo dice en lugar de mostrar controles.

No se implementaron configuraciones personalizadas con nombre: hay una sola configuración personalizada persistente.
