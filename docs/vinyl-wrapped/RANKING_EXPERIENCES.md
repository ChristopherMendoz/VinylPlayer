# Vinyl Wrapped — Experiencias interactivas de rankings

Implementado el 2026-12-03. Ese día compiló, pasó las pruebas unitarias y se instaló en el teléfono; se vio funcionando la apertura. El resto está por probar.

## Recorrido

Este es el del año; el semanal está en `WEEKLY_AND_YEARLY.md` y reutiliza canciones, álbumes y tarjetas.

**Primera canción** → introducción → minutos → evolución → **Top canciones** (revelación cinematográfica, Top 5 del 1 al 5) → canción del año → **Top álbumes** (cuenta atrás del 5 al 1) → **Top artistas** (sobre y tarjetas, del 1 al 5) → artista del año → resumen.

Deslizar cambia de tarjeta; en el primer o último extremo pasa a la historia vecina. Tocar avanza (tercio izquierdo: retrocede). El sobre se abre deslizando hacia arriba, tocándolo o con el botón.

## Apertura: primera canción

Fuente de verdad: la sesión más antigua del año en `listening_sessions` (`ListeningDao.firstSession`, por día y hora), con su hora real. Cuenta cualquier sesión guardada (≥ 1 s). Sin sesiones, la historia se omite; si el registro empezó a mitad de año, los textos hablan del «registro».

Secuencia (`WrappedIntroTrackScreen`, una sola corrutina): texto de expectativa ~1 s → portada con `spring(0.7, StiffnessLow)` desde escala 0,4 y −8° → etiqueta, título, artista y fecha. `IntroSongBackground` rebobina rápido y se calma al revelar; su reloj solo corre con la historia en pantalla.

Audio: la canción completa desde el principio, en bucle, fundido de 150 ms, con el mismo `WrappedAudioController`.

## Minutos escuchados

`WrappedMinutesScreen` sobre `MinutesStatsData`, derivado de `YearSummary`: total de `listening_daily_stats`; día récord con `ListeningDao.recordDay` (suma por día, el más antiguo gana los empates); equivalencia `minutos / 1440` truncada. No hay población de oyentes, así que el percentil queda nulo y se muestra el mes más musical. Secuencia en una corrutina: frase (900 ms) → contador (1,5 s) → pulso 1,15 con `spring(0.5)` → detalles. Suena la música ambiental. Fondo en `MinutesBackground`.

## Vistas e identidad visual (2026-12-03)

Prevalecen sobre lo descrito antes para estas pantallas. Las capturas del usuario sirven de referencia de estructura, pero la identidad es propia (para no parecer copia): surcos de vinilo, discos y fundas, dorado, cobre, salvia y crema sobre negro, títulos serif y textos propios.

- Navegación: historias en vertical (basta un arrastre del 12 %); cabecera con disco girando y canción que suena; pie con ranking, Compartir y siguiente.
- Canciones: revelaciones y una lista «cara A» con fundas y discos.
- Álbumes: cuenta atrás; las fundas entran por la derecha y el disco sale girando; canción aleatoria del álbum; al final, estantería y lista.
- Artistas: sobre, cartas con cara A/B (tocar gira, deslizar a la derecha avanza) y resumen en discos.
- Resumen final: carrusel «Tu año en vinilo»; la imagen compartida sigue el mismo diseño.
- Las vistas informativas escriben sus textos letra por letra (`TypedText`).
- Las vistas de un artista (cartas, «Artista del año» y su tarjeta final) solo reproducen canciones suyas, una tras otra, sin pasar al ambiente. El resumen «Las voces de tu año» alterna canciones de los artistas del top (hasta 5 de cada uno).
- Toda reproducción empieza en un punto aleatorio (8–70 % de la canción).
- Sin datos inventados: no hay percentiles, puestos globales ni género.

## Revelación de canciones

`CinematicReveal` (solo conoce imágenes, reutilizable por otros rankings) y `CollageCovers`:

1. 1200 ms de collage: 13 portadas alrededor de la ganadora, una por álbum, con deriva y profundidad.
2. 1150 ms de cámara (`CubicBezierEasing(0.22, 1, 0.36, 1)`): una transformación común lleva la portada objetivo al centro a ~70 % del ancho (menos en pantallas bajas) mientras las demás se desvanecen.
3. Posición, título, artista y estadísticas entran en cuatro pasos.

El fragmento empieza a la vez (sin espera de asentamiento, fundido de 250 ms). Deslizar o tocar los bordes cambia de canción; tocar el centro salta al final. No hay animaciones infinitas.

## Música ambiental

Ninguna vista con datos queda en silencio. Las historias sin canción propia, el sobre cerrado, los rankings y los meses piden su ambiente (`WrappedAudioController.ambient`): una canción al azar entre todas las escuchadas ese año (`YearSummary.heard`) que sigan en el dispositivo, desde el 35 %, con fundido de 150 ms; al terminar suena otra. Sin repetir hasta agotar las demás. Las canciones protagonistas no cambian; cuando su fragmento termina o falta el archivo, continúa el ambiente. Si otra app toma el audio o se desconectan los auriculares, el sonido queda desactivado.

## Audio

- `WrappedAudioController` usa un `ExoPlayer` propio y efímero, **sin `MediaSession`**. Reutilizar el del servicio obligaría a sustituir la fila, `PlayerViewModel` guardaría el fragmento como canción actual y el tracker lo contaría.
- Del reproductor principal solo se usa `MainPlayback`: pausar (`holdForPreview`) y reanudar (`releasePreviewHold`). Fila, índice, canción y posición no cambian.
- Se pausa solo cuando un fragmento está listo. Se reanuda al salir de Wrapped o al silenciar, y solo si lo pausó Wrapped y sigue en la misma entrada de la fila. El temporizador de apagado anula la reanudación.
- Si el usuario reanuda su música (notificación, auriculares), el fragmento calla y el sonido queda desactivado.
- Foco de audio y desconexión de auriculares gestionados en el reproductor de fragmentos. En segundo plano se libera.
- Fragmento: 20 s desde el 35 % de la canción, con fundidos (`PreviewSettings`).
- Selección (`PreviewCues`, `PreviewRotation`): canciones, la propia; álbumes, una escuchada de ese álbum; artistas, cualquiera de la biblioteca que lo acredite. Sin repetir hasta agotar las demás.

## Pendiente de validar en dispositivo

Pausa y reanudación (también tras cambio de tema o de fuente con Wrapped abierto); gestos anidados entre tarjetas e historias; apertura del sobre; pantallas pequeñas y fuente grande; formatos que no permitan saltar al 35 %.
