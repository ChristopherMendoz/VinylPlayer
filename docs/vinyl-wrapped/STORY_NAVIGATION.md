# Navegación de las historias

Las historias avanzan solas, pero nunca mientras algo se está animando ni mientras el lector está interactuando.

## Piezas

- `WrappedStoryController` (`StoryNavigation.kt`): única fuente de verdad. Un solo `run` por historia en reposo (reiniciado por `LaunchedEffect` al cambiar de historia, de página interna o de `restart`), así que una recomposición no puede crear otro temporizador ni un segundo avance.
- `WrappedStoryConfig` / `storyConfig(...)`: modo de avance y **tiempo de observación** de cada historia. No contiene duraciones de animación.
- `StoryProgressBar`: un segmento por historia; lee el controlador al dibujar, sin recomponer.

## Dos fases

1. **Animación.** Cualquier cosa que aparece toma un *hold* mediante `HoldStory(busy)` con su **estado real**; el tiempo de observación no corre.
2. **Observación.** Sin holds, el segmento se llena durante el tiempo configurado y la historia avanza.

Fuentes de los holds (todas estados reales, ninguna estimación):

| Pieza | Estado observado |
|---|---|
| `Reveal` | `animateFloatAsState` aún no llegó a 1 |
| `TypedText` | letras escritas < total |
| barras de comparación, días y meses | `growth` < 1 |
| `RevealStep` (`AnimatedVisibility`) | `transition.isRunning` |
| `AnimatedContent` de Songs, Albums, Artists | `transition.isRunning` |
| Minutos, primera canción, `CinematicReveal` | la secuencia aún no terminó (`sequenceDone`, se reinicia al entrar) |
| Lista de canciones, estantería de álbumes, llegada del primer álbum | `Animatable` < destino |
| Pagers internos | `isScrollInProgress` |

Como cada animación informa de su estado, una comparación con menos datos termina antes y una con más (más filas, más texto) espera lo que necesite.

Un hold que nunca se liberara por un error de estado se ignora tras 30 s (`HOLD_FAILSAFE_MS`). No es la duración de ninguna animación: es solo una red de seguridad.

## Modos

- `AUTOMATIC` / `AFTER_ANIMATION`: avanzan tras la observación (en la práctica se comportan igual: ambas esperan los holds).
- `INTERACTIVE` (Top álbumes, Top artistas): el tiempo solo corre cuando la experiencia declara `StoryDone`: el lector llegó a la estantería de álbumes o a la vista final de artistas. El sobre espera siempre su gesto.
- `MANUAL` (resumen final): no avanza ni cierra Wrapped por sí sola; la barra queda llena.

Top canciones tiene páginas internas (`StoryInner`): el temporizador recorre cada canción y la lista y, al final, pasa a la historia siguiente. Un deslizamiento del lector retiene el tiempo y lo reinicia en la página donde queda.

## Tiempos de observación (tras la animación)

Intro 3 s · Primera canción 4,5 s · Minutos 5 s · Evolución 4,5 s · Comparación 5–7 s (5 s + 0,3 s por línea; 3,5 s si no hay año o semana anterior) · cada canción del top 4,5 s · Canción del año 5 s · Artista del año 5,5 s · Artista de la semana, Actividad y Personalidad 5 s · Pocos artistas 4–6,5 s · Álbumes 4,5 s y Artistas 5 s después de llegar al final. Se ajustan en `storyConfig`.

## Pausa

Se detiene el tiempo (las animaciones siguen) con: botón de pausa, dedo sobre la pantalla (solo observa; todos los gestos siguen llegando a las historias), menú de índice abierto y la app fuera de primer plano. Al reanudar, el segmento continúa desde el mismo punto.

## Música

El controlador no toca el reproductor: `WrappedAudioController` se sigue gobernando por la historia en reposo, igual que antes.
