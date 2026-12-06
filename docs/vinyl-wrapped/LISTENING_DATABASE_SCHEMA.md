# Registro de escucha — Esquema Room

Base existente `vinylplayer.db`, versión 5 → **6**. `MIGRATION_5_6` solo crea tablas e índices nuevos; no toca `lyrics`, `artists` ni `artist_track_credits`.

## `listening_tracks`

Copia de la canción tal como se escuchó. Sobrevive al borrado del archivo.

| Columna | Notas |
|---|---|
| `trackId` | PK autoincremental, identidad interna estable |
| `songUri` | Último URI conocido |
| `title`, `artist`, `album` | Metadatos crudos |
| `albumArtist` | Etiqueta del archivo, puede ser nula |
| `albumKey` | Nula si el álbum es desconocido |
| `durationMs` | 0 si se desconoce |
| `fingerprint` | título, artista, álbum y segundos, normalizados |
| `firstSeenAt`, `updatedAt` | Milisegundos |

### Resolución de identidad

1. Mismo URI, duración a ±2 s y coincide al menos título, artista o álbum → misma canción; se actualizan metadatos (una edición de etiquetas conserva el historial).
2. Si no, la huella solo reconcilia un archivo reindexado: debe haber **una única** canción guardada con esa huella y el archivo de su URI antiguo ya no debe existir en MediaStore. Si hay varias candidatas o el archivo antiguo sigue ahí, no se fusiona.
3. Si no, canción nueva con su propio `trackId`.

Los rankings agrupan solo por `trackId`; nunca por título, artista, álbum ni su combinación. Cinco pistas llamadas «Bianca» del mismo álbum, artista y duración son cinco canciones con contadores independientes.

**Datos anteriores a esta regla:** los eventos solo guardan `trackId`, no el archivo exacto. Si dos pistas ya se habían fusionado, no hay información para repartir sus escuchas pasadas, así que se conservan tal cual y no se redistribuyen. No hay migración de Room.

## `listening_track_artists`

PK (`trackId`, `artistKey`); `name`, `position`. `artistKey` es `artistIdentity`, el mismo ID que el catálogo, de modo que las fotos coinciden. FK a `listening_tracks`.

## `listening_sessions`

`sessionId` (PK texto), `trackId`, `startedAt`, `lastActiveAt`, `startDay` (día local, *epoch day*), `listenedMs`, `contentMs`, `startPositionMs`, `endPositionMs`, `pauseCount`, `seekCount`, `countedPlay`, `endReason` (nula mientras está abierta). Índices: `trackId`, (`startDay`, `startedAt`).

## `listening_daily_stats`

PK (`epochDay`, `trackId`); `year`, `month`, `listenedMs`, `playCount`. Índices: (`year`, `month`), `trackId`.

Se actualiza en la misma transacción que la sesión. Los rankings leen esta tabla agrupada por mes y canción, nunca las sesiones. El tiempo se asigna al día en que se guardó (error máximo de un intervalo de 10 s en el cambio de día) y la reproducción al día en que alcanzó el umbral.

No se crean tablas de estadísticas por artista o álbum: se derivan de los agregados, así no pueden desincronizarse.

## Históricos

Nada se borra ni se sobrescribe al cambiar de año. La base queda incluida en la copia de seguridad de Android (`allowBackup="true"`, comportamiento ya existente).

## Versión 7

`listening_release_info` (clave `trackId`): pista, disco, totales, identificador y tipo de lanzamiento, compilación y fecha del archivo leído. Es una caché de etiquetas; `MIGRATION_6_7` solo crea la tabla.

## Versión 8

`wrapped_snapshots`: un resumen publicado por periodo; `MIGRATION_7_8` solo crea la tabla. Ver `WEEKLY_AND_YEARLY.md`.
