# Vinyl Wrapped — Plan de implementación y pruebas

## Fases

| Fase | Contenido | Estado |
|---|---|---|
| 0 | Auditoría | Hecha |
| 1 | Diseño y documentación | Hecha |
| 2 | Tracker, persistencia, integración en `PlaybackService` | Implementada |
| 3 | Cálculo de estadísticas y rankings | Implementada |
| 4 | Historias y pantallas de detalle | Implementada |
| 5 | Tarjetas para compartir | Implementada |
| 6 | Histórico por años y meses | Implementada |

La implementación inicial solo tuvo revisión estática (restricción del encargo). Después, el 2026-12-03, `testDebugUnitTest assembleDebug` terminó bien (51 pruebas, 0 fallos) y el SQL de `MIGRATION_5_6` coincide con el esquema que genera Room. En un dispositivo real se comprobaron la migración sobre datos reales, el registro con una pausa, el cierre por reinstalación (`INTERRUPTED`) y la apertura de Wrapped. **El resto de la lista siguiente está pendiente.**

## Organización

```
listening/domain   reglas, identidad y máquina de sesiones (sin Android)
listening/data     Room, escritura y monitor de Media3
wrapped/domain     modelos y calculador de rankings (sin Android)
wrapped/data       consultas
wrapped/ui         ViewModel, historias, detalles e imágenes
wrapped/share      tarjetas y diálogo de exportación
share/             guardado y envío de imágenes, común con las tarjetas de letra
```

## Pruebas unitarias (JUnit, sin dispositivo)

- `ListeningSessionTrackerTest`: continua, pausa, seek, cambio, final natural, repetición, continuidad con `setMediaItems`, duplicados en la cola, velocidad, error y fila vaciada.
- `ListeningRulesTest` y `TrackIdentityTest`: umbrales, canciones cortas, homónimas, etiquetas editadas, URI reutilizado, álbumes homónimos y desconocidos.
- `WrappedCalculatorTest`: orden de rankings, varios artistas, meses, menos de cinco elementos y año vacío.

## Pruebas en dispositivo (pendientes)

1. Actualizar sobre una instalación 1.3.1: la migración 5→6 conserva letras y artistas.
2. Reproducir 60 s, pausar 30 s, seguir 90 s, saltar 60 s, seguir 60 s: ≈ 210 s y una reproducción.
3. Pantalla apagada y app cerrada durante varias canciones.
4. Repetir una canción, repetir fila, aleatorio y cambiar el aleatorio a mitad de canción.
5. Forzar el cierre a mitad de canción, reabrir y continuar: una sola sesión.
6. Editar etiquetas, borrar una canción escuchada y revisar el resumen.
7. Historias en pantallas pequeñas y grandes, con fuente ampliada y sin imágenes.
8. Compartir y guardar las siete tarjetas (incluido Android 9 o anterior para el permiso).

Consulta útil: inspeccionar `listening_sessions` con el inspector de bases de datos de Android Studio.

## Semanal y anual (pendiente de probar en dispositivo)

- El resumen 2026 abierto: suma lo escuchado en diciembre; el 1 de enero pasa al historial.
- Ajustes: pausa al desconectar auriculares, orden «Recientes» y carpetas excluidas.
- Actualizar sobre la base v7: `MIGRATION_7_8` y conservación de datos.
- Publicar, cerrar, reabrir y comprobar que no hay duplicados; adelantar y atrasar la fecha.
- Guardar y releer un resumen grande (`WrappedSnapshotCodec`).
- Recorrido semanal completo, tarjetas, historial y vuelta de la música propia al salir de un resumen.
