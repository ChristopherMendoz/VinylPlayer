# Vinyl Wrapped — Metodología de rankings

Vigente desde el 2026-12-03. Los mismos cálculos (`WrappedCalculator`) se usan en año, mes, Top 5/10/20, tarjetas e históricos. Los números son propios de VinylPlayer y configurables en `WrappedMethodology`.

## Referencia

Spotify explica para Wrapped 2026 ([nota](https://newsroom.spotify.com/2026-12-02/wrapped-explained-listening-receipts/), [ayuda](https://support.spotify.com/us/article/spotify-wrapped-calculation/)): artistas ponderados por rol, canciones por reproducciones de más de 30 s, y álbumes por una puntuación de frecuencia y distribución con elegibilidad de 70 % de las pistas o 15 pistas, sin sencillos, EP ni recopilaciones. **No publica porcentajes ni fórmulas**; los de aquí no son los suyos.

## Canciones

Una reproducción válida suma 1 a la canción, sea cual sea el número de artistas. Se ordenan por reproducciones válidas, **nunca por minutos**.

Desempate: tiempo efectivo escuchado → primera escucha más antigua dentro del periodo → identificador de la canción (`trackId`).

De cada canción se conservan posición, portada propia (la incrustada en su archivo), título, artistas, reproducciones, tiempo, primera escucha del periodo y `trackId`.

## Reproducción válida (`ListeningRules`)

| Duración | Cuenta cuando |
|---|---|
| ≥ 31 s | 30 s de escucha efectiva |
| 30–31 s | duración menos 1 s |
| < 30 s | se recorrió el 80 % del contenido |
| desconocida | 30 s de escucha efectiva |

Una sesión cuenta como mucho una vez. Pausas y esperas no suman tiempo y un salto no crea otra reproducción. El tiempo se registra llegue o no al umbral. El reproductor temporal de Wrapped no está observado, así que sus fragmentos no cuentan.

## Primera escucha

La de la primera sesión guardada (≥ 1 s, haya llegado o no al umbral) **dentro del periodo** (`FirstHeard`). Si un día tiene escucha pero ninguna sesión empezó en él, venía de antes de medianoche y se toma el inicio de ese día. Nunca se usan fechas del archivo, de la biblioteca ni del lanzamiento. Cada semana, mes y año calcula la suya.

## Artistas

Cada reproducción válida reparte exactamente 1 crédito (enteros en millonésimas):

- Un artista: 100 %.
- Varios: 70 % al principal; el 30 % restante entre los demás según su peso (colaborador 1, featuring 0,75).

Roles (`ArtistRoles`):
1. Featuring: nombres tras `feat.`, `ft.` o `featuring` en la etiqueta de artista o en el título. En esas listas `&` separa invitados.
2. Principal: entre los no marcados, el que nombre la etiqueta de artista del álbum; si no, el primero escrito en el archivo. Nunca por orden alfabético.
3. El resto son colaboradores.

Los porcentajes (70/30, featuring 0,75) son de VinylPlayer y se cambian en `WrappedMethodology`.

Se acumula **todo el catálogo escuchado** del artista en el periodo, no solo sus canciones del top.

Orden: crédito ponderado → reproducciones válidas como artista principal → tiempo efectivo de las canciones que lo acreditan → primera escucha más antigua del periodo → clave del artista.

Las reproducciones y el tiempo mostrados son reales, sin ponderar. El tiempo de una colaboración aparece en cada participante, por lo que los tiempos de los artistas no se suman.

**Identidad:** el nombre normalizado (Unicode NFKC, mayúsculas y espacios). Los acentos distinguen. Un artista repetido en los créditos de una canción cuenta una vez. Una canción sin artista identificado entra en canciones pero no en artistas.

### Elegibilidad del año

La experiencia completa de top artistas (sobre y tarjetas) pide al menos 5 artistas distintos con reproducción válida (`minArtistsForYear`). Con menos, una historia muestra los que hay. No cambia puntuaciones ni posiciones, y las semanas no tienen este requisito.

## Álbumes

Pista distinta: título y disco, con al menos una reproducción válida en el periodo.

**Total de pistas** (solo de las etiquetas): `trackTotal`; en varios discos, la suma de todos, y desconocido si falta alguno. Se descarta si contradice lo escuchado. Entre valores distintos gana el más repetido (a igualdad, el mayor). Nunca se deduce de la biblioteca.

**Elegibilidad**
- Total conocido: distintas ≥ mín(15, techo(70 % del total)); totales de 6 o menos se tratan como sencillo o EP.
- Total desconocido: al menos 7 distintas (con menos no se puede descartar que sea sencillo o EP).
- Excluidos: marca de compilación, tipo MusicBrainz single/EP/compilation, artista de álbum «Various Artists»/«Varios artistas», nombre terminado en «- Single», «- EP», «(EP)», «(Single)» o « EP».

**Puntuación** = volumen × (0,5 + 0,5·equilibrio) × (0,5 + 0,5·cobertura)
- volumen = Σ mín(reproducciones de la pista, 3 × mediana del álbum);
- equilibrio = (Σc)² / Σc² / distintas (1 = reparto igual);
- cobertura = distintas / total; si se desconoce, 0,70 solo para puntuar.

Ediciones: dos identificadores MusicBrainz de lanzamiento distintos son dos álbumes.

## Datos

Las etiquetas de lanzamiento se leen al abrir Wrapped y se guardan en `listening_release_info` (migración 6→7, solo añade). Sesiones y totales diarios no cambian ni necesitan reconstrucción: los rankings se calculan sobre ellos una vez, al publicar cada semana o año, y se guardan (`WEEKLY_AND_YEARLY.md`).

## Versiones y reconstrucción

Cada resumen guarda la metodología con la que se calculó (`WrappedMethodology.stamp`, versión 2; sin marca = 1). Cambiar pesos o desempates **no** toca los resúmenes guardados: solo afecta a los que se publiquen después y al año que siga abierto.

Recalcular un resumen consolidado debe ser una decisión explícita: una versión de la app borra las filas de `wrapped_snapshots` cuyo sello quiera sustituir y `publishPending` las vuelve a generar desde el historial, que no se modifica. Al cambiar pesos o reglas de orden hay que subir `VERSION`.

## Limitaciones

- Las escuchas se asocian a la canción, no a la versión de sus etiquetas: retiquetar antes de publicar cambia sus créditos en ese resumen.

- Dos artistas principales no se distinguen sin marcas: gana el artista del álbum o el primero.
- Nombres con coma se siguen separando; un grupo con `&` dentro de una lista de invitados se divide si no está acreditado aparte.
- Archivos borrados antes de leer sus etiquetas quedan con total desconocido.
- Sin identificador de lanzamiento, ediciones con el mismo nombre y artista se juntan.
- Un total de pistas por disco mal etiquetado como total del álbum infla el total.
- Un mes aislado puede no tener ningún álbum elegible.
