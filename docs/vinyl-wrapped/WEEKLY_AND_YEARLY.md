# Vinyl Wrapped — Resúmenes semanal y anual

Implementado el 2026-12-03 (versión 1.4.0). Compila y pasa las pruebas unitarias; falta probarlo en el teléfono.

## Un solo motor

```
listening_daily_stats ─► WrappedCalculator.summary(periodo) ─► WrappedSummary
                                                                  │ al terminar el periodo
                                                                  ▼
                                                          wrapped_snapshots ─► lista e historias
```

El semanal y el anual usan las mismas reglas (`WrappedCalculator.period`, `RANKING_METHODOLOGY.md`, `ListeningRules`). Solo cambian el intervalo y el desglose: meses en el año, días en la semana. El proyecto no tiene exclusiones de géneros ni de playlists.

## Calendario (`WrappedCalendar`)

| | Semanal | Anual |
|---|---|---|
| Intervalo `[inicio, fin)` | lunes a lunes | 1 de enero a 1 de diciembre |
| Identificador | `weekly-<año ISO>-W<nn>` | `yearly-<año>` |
| Visible desde | el lunes siguiente | 1 de diciembre |
| Destacado | 7 días | hasta el 1 de enero |

### Excepción de lanzamiento: 2026

El historial empezó en diciembre de 2026, así que **solo ese año** cuenta de enero a diciembre. Se ve desde el 1 de diciembre y se recalcula cada vez que se lee (`WrappedCalendar.livePeriod`), sin guardarse. El 1 de enero de 2027 deja de destacarse, se consolida y pasa al historial. De 2027 en adelante rige la tabla. La constante es `LAUNCH_YEAR`.

Los periodos son **días locales**: cada escucha queda archivada en el día local en que ocurrió, así que cambiar de zona horaria no la mueve. Diciembre no entra en ningún año; sí en sus semanas. La semana ISO 53 de 2026 incluye días de 2027.

## Publicación (`WrappedRepository.publishPending`)

- Se ejecuta al volver a la app, al abrir Wrapped y una vez al día con WorkManager (`WrappedPublicationWorker`).
- Publica **todos** los periodos terminados que tengan escucha y no estén guardados, aunque la app no se haya abierto en semanas. Un periodo sin escucha no genera resumen.
- Qué está destacado se decide por la fecha actual, no por cuándo corrió el trabajo.
- Un `Mutex` evita dos publicadores a la vez; la clave primaria con `IGNORE` impide duplicados; cada periodo se lee en una transacción. Si se interrumpe, se retoma la próxima vez.

### Fecha del dispositivo

- Un resumen cuya publicación aún no ha llegado no se muestra.
- Si hoy cae **dentro** del periodo de un resumen guardado, ese resumen se creó con el reloj adelantado y está incompleto: se descarta y se publica cuando el periodo termine. Es la única corrección automática; los datos salen intactos del historial.
- Limitación: adelantar el reloj y no volver nunca a una fecha dentro de ese periodo deja el resumen incompleto.

## Consolidación y persistencia

Tabla `wrapped_snapshots` (Room v8, `MIGRATION_7_8`, solo la crea).

| Columnas | Uso |
|---|---|
| `id`, `type`, `year`, `weekNumber`, `startDay`, `endDay` | identidad del periodo |
| `publishDay`, `availableUntilDay`, `generatedAt` | calendario |
| `listenedMs`, `artist*`, `song*` | la lista del historial, sin descodificar |
| `formatVersion`, `statistics` | resumen completo en JSON comprimido (`WrappedSnapshotCodec`) |

No hay columna `isFinalized`: solo se guardan periodos terminados (el año de lanzamiento, aún abierto, no se guarda), así que toda fila está consolidada. El resumen lleva su copia de cada canción citada; retiquetar o borrar archivos no cambia sus cifras. Las imágenes y el audio se buscan en la biblioteca actual y, si faltan, se muestra un disco o la inicial y suena otra canción del periodo, o nada.

Antes de esta versión no se guardaba ningún resumen, así que no hay nada que migrar. El resumen anual en curso, que se podía abrir en cualquier momento, deja de existir.

Para rehacer a propósito un resumen habría que borrar su fila; la app no lo ofrece.

## Recorridos

- **Semanal:** minutos → artista de la semana → canciones → álbumes → actividad lunes–domingo → comparación → personalidad → tarjetas.
- **Anual:** el de siempre, con la evolución mensual y, a continuación, la comparación.

### Vista de comparación

Pone lado a lado minutos, reproducciones, canciones, artistas, días con música y el n.º 1 de artista y canción del periodo y del anterior. Si el anterior no tiene escucha, lo dice. Si el registro no lo cubre entero, lo advierte y no da porcentaje.

Los rankings de artistas y canciones son los mismos en ambos (`RANKING_METHODOLOGY.md`). Un año con menos de 5 artistas cambia el sobre por una lista de los que hay.

Sin álbumes elegibles (misma regla en ambos; en una semana será frecuente) o sin artistas, la historia se omite.

### Comparación

Semana: solo si el registro cubre la anterior desde su lunes y tuvo escucha. Año: enero–noviembre del anterior, con 30 días de margen al inicio.

### Personalidad semanal (`WeekPersonality`)

Con al menos 5 reproducciones válidas, hasta tres de: un artista en ≥ 40 % de la escucha; una canción con ≥ 5 reproducciones; un álbum con ≥ 30 %; un día con ≥ 50 %; ≥ 8 artistas sin ninguno por encima del 25 %; música los siete días.

## Lista e historial

La pantalla de entrada muestra la semana destacada, el año destacado en diciembre y el historial separado en semanales y anuales. Abrir un resumen solo lo lee. Cada resumen abierto tiene su propio reproductor temporal, que se libera al volver a la lista y devuelve la música del usuario; la cola y el historial no se tocan.
