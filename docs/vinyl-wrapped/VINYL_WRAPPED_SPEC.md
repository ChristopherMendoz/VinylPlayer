# Vinyl Wrapped — Especificación

Resúmenes semanales y anuales de los hábitos musicales, calculados solo con las reproducciones registradas en el dispositivo. Funciona sin conexión. Calendario, historial y recorrido semanal: `WEEKLY_AND_YEARLY.md`. Las historias de abajo son las del año (enero a noviembre).

## Acceso

Botón «Vinyl Wrapped» en la barra superior de la biblioteca. Se abre a pantalla completa, siempre en tema oscuro y con el color de acento elegido (dorado por defecto).

## Historias

1. Portada: año y desde cuándo hay registro.
2. Minutos escuchados: minutos, horas, reproducciones, canciones distintas y comparación con el año anterior si es justa.
3. Evolución mensual: barras por mes, mes más activo y acceso al detalle de cada mes.
4. Artista del año: foto, reproducciones, tiempo, participación y sus canciones más escuchadas.
5. Top 5 de artistas.
6. Canción del año: portada propia, artistas, posición, reproducciones y minutos.
7. Top 5 de canciones.
8. Top 5 de álbumes.
9. Primera canción registrada del año.
10. Resumen final.

Una historia sin datos se omite. Navegación: deslizar, tocar el lado izquierdo o derecho, botones Anterior/Siguiente, o saltar desde el índice o la barra de progreso. No avanzan solas.

## Pantallas de detalle

- **Rankings** de artistas, canciones y álbumes con Top 5, 10 y 20. Cada fila abre las estadísticas del elemento (reproducciones, tiempo, participación y reparto mensual).
- **Meses:** selector de mes, minutos, reproducciones, comparación con el mes anterior, top de canciones, artistas y álbumes, y evolución de los artistas principales del año.
- **Historial:** la pantalla de entrada lista los resúmenes publicados.

## Tarjetas para compartir

1080×1920, dibujadas con `android.graphics` (no son capturas): minutos, artista del año, top 5 de artistas, top 5 de canciones, canción del año, top de álbumes y resumen general. Se comparten o se guardan en `Imágenes/VinylPlayer`.

## Reglas de rankings

| Estadística | Orden | Desempate | Requisito mínimo |
|---|---|---|---|
| Canciones | Reproducciones válidas | Tiempo, primera escucha, `trackId` | 1 reproducción válida |
| Artistas | Crédito ponderado | Reproducciones como principal, tiempo, primera escucha, clave | 1 reproducción válida (el top completo del año, 5 artistas) |
| Álbumes | Puntuación de álbum | Reproducciones, tiempo | Elegibilidad (`RANKING_METHODOLOGY.md`) |
| Mes más activo | Tiempo | El mes más antiguo | Algo de escucha |
| Primera canción | Primera sesión del año | — | Sesión registrada (≥ 1 s) |

### Artistas múltiples

Cada reproducción reparte un crédito entre los artistas acreditados según su rol; las reproducciones y el tiempo de cada artista siguen siendo reales y sus totales **no se suman**. La «participación» es el porcentaje del tiempo total del periodo en el que ese artista estuvo acreditado; la suma puede superar el 100 %. Detalle en `RANKING_METHODOLOGY.md`.

### Identidad de álbum

Nombre normalizado + etiqueta de artista de álbum; si falta, el artista principal de la canción. Identificadores de lanzamiento distintos separan ediciones. «Álbum desconocido» no entra en el ranking.

## Datos insuficientes

- Sin registros: se explica que el historial empieza ahora.
- Registro empezado a mitad de año: se indica «Registro desde …».
- Un periodo sin terminar no tiene resumen.
- Comparación: solo si el registro cubre el periodo anterior (ver `WEEKLY_AND_YEARLY.md`).
- No se reconstruye nada a partir de favoritos ni de otros datos.

## Exclusiones

Sin géneros, playlists, funciones sociales, cuentas, servicios de pago ni dependencias de red para calcular. Las fotos de artistas usan la descarga que la app ya tenía; sin ellas se muestra la inicial.
