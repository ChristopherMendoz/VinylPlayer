# Theme Studio

Cuarto modo de tema, **Personalizado**, y un editor para diseñarlo. Los modos Oscuro, Claro y Según el sistema
no cambian: Theme Studio se integra en el mismo `MaterialTheme` que ya usa toda la app.

## Cómo llega un tema a cada pantalla

```
AppSettings.themeMode = CUSTOM  +  AppSettings.customThemeId
        │                                   │
        │                       ThemeRepository.resolve(id)  →  CustomTheme
        ▼                                   ▼
VinylPlayerTheme(themeMode, …, customTheme)
   ├─ darkTheme / primary (acento) salen del tema
   ├─ ColorScheme base (dark o light de siempre) + ColorScheme.withCustomTheme(theme)
   └─ LocalCustomTheme  →  fondo con capas (themedScreenBackground)
```

Cada rol de color se traduce a los tokens de `MaterialTheme.colorScheme` que ya leen las pantallas, así que
llega a biblioteca, ajustes, diálogos, menús y hojas sin tocarlas una a una:

| Rol (`ColorRole`)      | Tokens que pinta                                                   |
|------------------------|--------------------------------------------------------------------|
| Fondo general          | `background`, `surfaceContainerLowest` y la base bajo las capas    |
| Tarjetas y paneles     | `surfaceContainer`, `surfaceContainerHigh/Highest`, `surfaceVariant` |
| Diálogos, menús, hojas | `surface`, `surfaceContainerLow`                                   |
| Acento                 | `primary` y derivados (`onPrimary` se recalcula por contraste)     |
| Texto principal        | `onBackground`, `onSurface`                                        |
| Texto secundario       | `onSurfaceVariant`                                                 |
| Líneas y bordes        | `outline`, `outlineVariant`                                        |

## Prioridad de colores

1. **Color de portada** donde ya existe (álbumes, reproductor, mini reproductor, letras): no cambia.
2. **Tema Personalizado** (capas y roles).
3. Tema global Oscuro/Claro/Sistema, cuando el modo no es Personalizado.

El tema personalizado no modifica el color de acento global del usuario (`accentColor`): en modo Personalizado
se ignora y en los demás modos sigue como estaba.
Vinyl Wrapped es siempre oscuro, pero en modo Personalizado toma el acento del tema.

## Código

Paquete `theme` (modelo, sin interfaz salvo el dibujo):

- `ThemeModels.kt`: `CustomTheme`, `ColorRole`, `ThemeLayer`, `BackgroundSpec`, `GradientStop`, `ThemeLimits`.
- `ColorMath.kt`: HEX, HSV, contraste WCAG, color legible. HSL se reutiliza de `AccentColorValue`.
- `ThemeBackground.kt`: dibujo de fondos (sólido, lineal, radial, barrido) y de la pila de capas.
- `ThemeScheme.kt`: `ColorScheme.withCustomTheme`.
- `ThemeJson.kt`: serialización y lectura estricta.
- `ThemeRepository.kt`: biblioteca de temas del usuario.
- `ThemePresets.kt`: Medianoche, Atardecer, Aurora y Papel.
- `ThemeContrast.kt`: comprobaciones de legibilidad.

Paquete `ui.studio` (interfaz): `ThemeStudio.kt` (diálogo, pestañas, vista previa, biblioteca),
`ColorPicker.kt` (rueda, RGB, HEX, HSV/HSL, alfa), `BackgroundEditor.kt` (degradados y puntos de color).

## Persistencia

- Todos los temas del usuario: **un solo documento JSON** bajo una clave de `SharedPreferences`
  (`vinylplayer_themes`), escrito de una vez. Un tema dañado se omite al leer, no pierde el resto.
- Tema activo: `custom_theme_id` en las preferencias de ajustes. Cambiar a Oscuro, Claro o Sistema no lo borra.
- Si el tema activo se elimina, se usa el preset Medianoche.
- Los presets no se guardan: son datos fijos en código. Para cambiarlos se duplican.
- Cada tema lleva su `format` (versión). Hoy es 1; una versión mayor se rechaza con un mensaje claro.

## Formato de exportación

JSON con `format`, `id`, `name`, `dark`, `createdAt`, `modifiedAt`, `colors` (siete roles, `#RRGGBBAA`) y `layers`
(cada una con `kind`, `angle`, `centerX`, `centerY`, `radius`, `reversed`, `opacity` y `stops`).

Al importar se valida todo antes de crear nada: versión, nombre, colores, tipos de degradado, 2–8 colores por capa,
como máximo 4 capas, rangos numéricos finitos y tamaño del archivo (256 KB). El tema importado recibe un id nuevo y
nunca sustituye a un preset ni a otro tema. Si el archivo no es válido, no cambia nada y se informa del motivo.

## HEX

Se aceptan `#RGB`, `#RRGGBB` y `#RRGGBBAA` (alfa al final, como CSS). **No se acepta ARGB** (`#AARRGGBB`) porque no
se distingue de RGBA. El selector de acento antiguo (Apariencia) sigue usando `#AARRGGBB`; no se ha tocado.

## Contraste

`ThemeContrast` comprueba texto y acento sobre el fondo, las tarjetas y los diálogos (4,5:1 para el texto principal,
3:1 para el secundario y el acento). Sobre degradados se muestrea el fondo en 9 puntos y decide el peor, no un
promedio. Solo avisa: no cambia nada sin confirmación, y la mejora automática muestra antes cada cambio
(solo mueve el brillo, nunca el tono).

## Límites

4 capas, 8 colores por capa, 40 temas guardados, nombre de 40 caracteres.

## Malla y efectos

- **Malla**: de 2 a 6 manchas de color (posición, alcance y color con alfa), arrastrables en un panel. Se dibuja con
  degradados radiales suavizados, sin dependencias.
- **Efectos** (capas que se apilan sobre las de abajo): *Surcos de vinilo*, *Grano* (disposición fija, no parpadea) y *Viñeta*.
- Presets nuevos: Nebulosa (malla + viñeta) y Surco (radial + surcos + grano).

## Roles añadidos

- Las barras que quedan fijas al desplazarse no tienen color propio: pintan el fondo del tema, así que continúan lo que las rodea.
- **Texto deshabilitado** (`text_disabled`): píldoras y controles propios (`disabledContentColor`).
- **Fondo del reproductor**: `playerLayers`, usado solo si el fondo del reproductor es «sólido»; si está vacío se usa el general.
- Los documentos antiguos sin estos campos siguen siendo válidos (los roles opcionales toman su valor por defecto).

## Volver al tema anterior

Al aplicar otro tema se guarda el activo como «anterior» (`previous_theme_id`); la pestaña Temas ofrece «Volver a …».

## Pendiente

- Iconos, sliders y switches con color propio (siguen el acento y el texto).
- Pantallas con color de portada o `VinylPalette` fijo (vinilo, etc.) no siguen el tema, por diseño o sin migrar.
- Tests de `ThemeJson` y `ThemeContrast`: `org.json` es un stub en tests JVM; haría falta Robolectric o la dependencia `org.json:json` de prueba.
- `ColorMathTest` está escrito pero no se ha ejecutado.
- Esta ampliación (malla, efectos, roles, volver al anterior) se escribió sin poder volver a compilar al final: la última compilación correcta fue antes de añadir «volver al anterior».
