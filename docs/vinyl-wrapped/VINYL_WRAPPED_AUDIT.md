# Vinyl Wrapped — Auditoría inicial (Fase 0)

Fecha: 2026-12-03. Basada en el código de `main` (versión 1.3.1). Revisión estática.

## Estructura real

Un solo módulo `app`, sin capas `domain/data/presentation` formales:

| Paquete | Contenido |
|---|---|
| `data/` | Modelos (`MusicFile`, `QueueEntry`, `Playlist`), `MusicRepository`, Room, créditos, letras, imágenes de artistas |
| `player/` | `PlaybackService` (ExoPlayer + `MediaSession`), `MusicPlayer` (`MediaController`) |
| `settings/` | Preferencias en `SharedPreferences` |
| `ui/` | `PlayerViewModel` único, `MainScreen`, sistema de diseño, `lyricsshare/` |

No hay inyección de dependencias ni librería de navegación: `MainScreen` conmuta vistas con un `enum`.

## Reproducción

- `PlaybackService` crea el `ExoPlayer`, el ecualizador y la `MediaSession`. No registra ningún `Player.Listener`.
- `MusicPlayer` es el cliente. `MainActivity.onDestroy` y `DisposableEffect` en `MainScreen` lo liberan, así que **nada ligado a la UI ve la reproducción en segundo plano**.
- La cola completa vive en ExoPlayer (`setMediaItems`), que avanza solo. La repetición de una canción usa `REPEAT_MODE_ONE`. El aleatorio es el orden de la propia cola.
- `PlayerViewModel.handleTrackEnded` solo actúa al llegar a `STATE_ENDED`.
- Cambiar de canción desde la app (`playSelected`) llama a `setMediaItems`, que Media3 notifica como `PLAYLIST_CHANGED`, no como `SEEK`. Ese mismo camino se usa para reordenar la fila o refrescar la biblioteca **sin cambiar de canción**.
- `updateQueueMetadata` usa `replaceMediaItem` tras editar etiquetas.
- `MediaItem.mediaId` es el `QueueEntry.id` (UUID por aparición en la cola). El URI viaja en `localConfiguration`; los metadatos llevan título, artista (cadena cruda) y álbum, pero no la duración.
- Sesión persistida en `SharedPreferences` (`queue_cache`, `current_file_cache`, `current_position_ms`, guardada cada 5 s mientras la UI vive).
- ExoPlayer no configura `AudioAttributes` ni *audio focus*, ni pausa al desconectar auriculares.

## Persistencia

- `VinylDatabase` (`data/LyricsDatabase.kt`), versión 5, `exportSchema = false`, migraciones 1→5 manuales.
- Tablas: `lyrics`, `artists`, `artist_track_credits`.
- `artist_track_credits` **se vacía y reconstruye en cada escaneo** y `artists` borra los no usados. No sirve como histórico.
- No existe ningún registro de reproducciones, contadores ni «reproducidas recientemente». El historial empieza desde cero.

## Identificadores y metadatos

- `MusicFile` no tiene ID propio: la identidad de facto es el URI de MediaStore (favoritos, playlists, letras, créditos). Android puede reasignarlo al reindexar o mover archivos.
- No hay `albumId` ni artista de álbum. La biblioteca agrupa álbumes **solo por nombre exacto**.
- Créditos: `parseArtistCredits` separa por comas; el primero es principal y el resto colaboradores. `artistIdentity` normaliza (NFKC, espacios, mayúsculas) y da el ID de artista.
- Portadas: cada archivo tiene su imagen incrustada (`readArtwork`, `readHighResArtwork`). La portada de álbum elegida se guarda en `vinylplayer_album_artwork`.
- Fotos de artista: `filesDir/artist-images`, accesibles por `artistId` mediante `ArtistImageRepository`.

## Diseño y componentes reutilizables

- `VinylPlayerTheme`, `VinylPalette`, `VinylSpacing`, `VinylShapes`, `LibraryPill`, `GroupedSurface`, `SectionLabel`, `IconBadge`.
- `LyricsCardExporter`: compartir y guardar en galería son genéricos salvo nombres de archivo y textos. El dibujo (`LyricsCardRenderer`) es específico de letras.
- `FileProvider` ya declarado.
- `parseArtistCredits`, `consolidateAlbumArtists`, `chooseAlbumCoverTrack`, `MusicRepository`.
- Compose Foundation 1.7.6 trae `HorizontalPager`: no hacen falta dependencias nuevas.

## Riesgos de integración

| Riesgo | Mitigación adoptada |
|---|---|
| Un tracker en la UI perdería la reproducción en segundo plano | `Player.Listener` en `PlaybackService` |
| `setMediaItems` con la misma canción contaría sesiones duplicadas | Regla de continuidad por entrada de cola, URI y posición |
| Restaurar tras matar el proceso contaría dos veces la misma escucha | Retomar la sesión interrumpida si la posición coincide |
| Reutilización o cambio de URI | Identidad con URI + duración + metadatos, y huella como respaldo |
| `artist_track_credits` es volátil | Copia propia de créditos junto al historial |
| Álbumes homónimos | Clave = álbum + artista de álbum (etiqueta) o artista principal |
| Migración Room incorrecta bloquearía el arranque | Migración 5→6 solo aditiva |
| Escrituras al cerrar el servicio | Escritor único con ámbito de proceso y guardado periódico |
