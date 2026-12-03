# Registro de escucha — Arquitectura

## Capas

```
ExoPlayer (PlaybackService)
   │ Player.Listener + guardado cada 10 s mientras suena
   ▼
PlaybackListeningMonitor        listening/data     traduce Media3 a estados simples
   ▼
ListeningSessionTracker         listening/domain   máquina de sesiones, Kotlin puro
   │ SessionUpdate (totales acumulados)
   ▼
ListeningRecorder               listening/data     cola de escritura ordenada, ámbito de proceso
   ▼
ListeningStore                  listening/data     identidad, validez y agregados (Room)
```

El reproductor solo conoce `PlaybackListeningMonitor`. La UI, el ViewModel y `MusicPlayer` no intervienen en el registro.

## Flujo de eventos

El monitor reúne `onPositionDiscontinuity` y `onMediaItemTransition` como pistas y evalúa el estado una vez por lote en `onEvents`.

| Situación | Efecto |
|---|---|
| `isPlaying` pasa a verdadero | Abre sesión si no hay una; arranca el intervalo |
| Pausa, *buffering*, supresión | Cierra el intervalo y guarda; la sesión sigue abierta |
| Seek dentro de la canción | Sin cambio de sesión; cuenta un salto |
| Avance automático o repetición | Cierra `COMPLETED`, abre otra |
| `STATE_ENDED` | Cierra `COMPLETED` |
| Cambio con *seek* a otra entrada | Cierra `SKIPPED` |
| Cambio por `setMediaItems` a otra canción | Cierra `CHANGED` |
| `setMediaItems` con la misma entrada de cola | Misma sesión |
| Misma canción en otra entrada, misma posición (±5 s) | Misma sesión |
| Fila vaciada | Cierra `STOPPED` |
| Error del reproductor | Cierra `ERROR` |
| `onDestroy` del servicio | Cierra `SERVICE_DESTROYED` |
| Proceso eliminado | La sesión queda abierta; al arrancar pasa a `INTERRUPTED` |

## Tiempo efectivo

Se suma tiempo de reloj monotónico (`SystemClock.elapsedRealtime`) solo mientras `isPlaying` es verdadero. No se usan diferencias de posición, así que pausas y saltos no suman. A velocidad 2×, un minuto escuchado es un minuto; aparte se acumula el contenido recorrido (reloj × velocidad) para validar canciones cortas.

## Reproducción válida

Centralizada en `ListeningRules`:

- Duración ≥ 30 s o desconocida: 30 s efectivos (para canciones de 30–31 s, duración menos 1 s).
- Duración < 30 s: contenido recorrido ≥ 80 % de la duración.
- Una sesión cuenta como máximo una reproducción. El tiempo se suma aunque no sea válida.
- Sesiones de menos de 1 s no se guardan.

## Resistencia a cierres

- Guardado en cada pausa, cambio de canción y cada 10 s de reproducción: un cierre inesperado pierde como mucho unos 10 s.
- Una sesión nueva que arranca a mitad de canción **retoma** la anterior de esa canción si terminó como `INTERRUPTED`, `SERVICE_DESTROYED` o `ERROR`, hace menos de 24 h y en una posición a ±15 s. Evita contar dos veces al restaurar.
- Los registros son idempotentes: cada actualización lleva totales acumulados y el almacén aplica solo la diferencia.

## Coste

Sin consultas por segundo. Una transacción corta cada 10 s en un hilo de E/S; los errores de base de datos se capturan y no afectan a la reproducción.
