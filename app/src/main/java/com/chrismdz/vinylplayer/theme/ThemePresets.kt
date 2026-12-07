package com.chrismdz.vinylplayer.theme

/**
 * Starting points. They are fixed data, defined here and never stored; the library offers them next to
 * the user's own themes, and a preset is changed by duplicating it. Nothing in them is random.
 */
internal object ThemePresets {
    private fun stop(position: Float, argb: Long) = GradientStop(position, argb.toInt())

    private fun colors(
        background: Long, card: Long, sheet: Long, accent: Long, text: Long, secondary: Long, outline: Long,
        navigation: Long, disabled: Long
    ) = mapOf(
        ColorRole.BACKGROUND to background.toInt(),
        ColorRole.CARD to card.toInt(),
        ColorRole.SHEET to sheet.toInt(),
        ColorRole.ACCENT to accent.toInt(),
        ColorRole.TEXT to text.toInt(),
        ColorRole.TEXT_SECONDARY to secondary.toInt(),
        ColorRole.OUTLINE to outline.toInt(),
        ColorRole.NAVIGATION to navigation.toInt(),
        ColorRole.TEXT_DISABLED to disabled.toInt()
    )

    private fun preset(id: String, name: String, dark: Boolean, colors: Map<ColorRole, Int>, layers: List<ThemeLayer>) =
        CustomTheme(id = "preset-$id", name = name, dark = dark, colors = colors, layers = layers, createdAt = 0L, modifiedAt = 0L, builtIn = true)

    val midnight = preset(
        "midnight", "Medianoche", true,
        colors(0xFF07060F, 0xFF17142A, 0xFF110F20, 0xFFA78BFA, 0xFFFFFFFF, 0xFFB9B4D6, 0x33FFFFFF, 0xFF100E1E, 0x66FFFFFF),
        listOf(
            ThemeLayer(
                "l1", BackgroundSpec(
                    BackgroundKind.RADIAL, listOf(stop(0f, 0xFF4B2BC8), stop(1f, 0x004B2BC8)),
                    centerX = 0.15f, centerY = 0f, radius = 1.0f
                ), opacity = 0.85f
            ),
            ThemeLayer(
                "l2", BackgroundSpec(
                    BackgroundKind.LINEAR, listOf(stop(0f, 0x00000000), stop(1f, 0xFF3A0CA3)), angle = 135f
                ), opacity = 0.35f
            )
        )
    )

    val sunset = preset(
        "sunset", "Atardecer", true,
        colors(0xFF14080C, 0xFF2A1219, 0xFF1F0D13, 0xFFFFB38A, 0xFFFFFFFF, 0xFFE3C2C2, 0x33FFFFFF, 0xFF1A0B11, 0x66FFFFFF),
        listOf(
            ThemeLayer(
                "l1", BackgroundSpec(
                    BackgroundKind.LINEAR,
                    listOf(stop(0f, 0xFFFF7A59), stop(0.5f, 0xFFC2185B), stop(1f, 0xFF3B0A45)), angle = 160f
                ), opacity = 0.55f
            )
        )
    )

    val aurora = preset(
        "aurora", "Aurora", true,
        colors(0xFF04110F, 0xFF0F2420, 0xFF0A1B18, 0xFF3DDBB0, 0xFFFFFFFF, 0xFFA8CFC6, 0x33FFFFFF, 0xFF081814, 0x66FFFFFF),
        listOf(
            ThemeLayer(
                "l1", BackgroundSpec(
                    BackgroundKind.SWEEP,
                    listOf(stop(0f, 0x6626E8B0), stop(0.35f, 0x6600A3FF), stop(0.7f, 0x668A5CFF), stop(1f, 0x6626E8B0)),
                    angle = 20f, centerX = 0.8f, centerY = 0.2f
                ), opacity = 0.7f
            ),
            ThemeLayer(
                "l2", BackgroundSpec(
                    BackgroundKind.RADIAL, listOf(stop(0f, 0xAA22D3A0), stop(1f, 0x0022D3A0)),
                    centerX = 0.1f, centerY = 0.95f, radius = 0.9f
                ), opacity = 0.6f
            )
        )
    )

    val paper = preset(
        "paper", "Papel", false,
        colors(0xFFF3F0EA, 0xFFFFFFFF, 0xFFFAF8F4, 0xFFB5651D, 0xFF1B1A17, 0xFF5E5A52, 0x331B1A17, 0xFFEDE8DE, 0x661B1A17),
        listOf(
            ThemeLayer(
                "l1", BackgroundSpec(
                    BackgroundKind.LINEAR, listOf(stop(0f, 0xFFFFFFFF), stop(1f, 0xFFE7E1D6)), angle = 90f
                ), opacity = 1f
            )
        )
    )

    /** A mesh of four blobs of colour with a vignette: shows what Malla and the effects can do. */
    val nebula = preset(
        "nebula", "Nebulosa", true,
        colors(0xFF05060E, 0xFF14172B, 0xFF0E1122, 0xFF7FB2FF, 0xFFFFFFFF, 0xFFB3BBD9, 0x33FFFFFF, 0xFF0B0D1B, 0x66FFFFFF),
        listOf(
            ThemeLayer(
                "l1", BackgroundSpec(
                    BackgroundKind.MESH, listOf(stop(0f, 0xFF000000), stop(1f, 0xFF000000)),
                    points = listOf(
                        MeshPoint(0.15f, 0.12f, 0xFF3A56D6.toInt(), 0.75f),
                        MeshPoint(0.9f, 0.3f, 0xFF8E3FD0.toInt(), 0.7f),
                        MeshPoint(0.2f, 0.75f, 0xFF1D8FA8.toInt(), 0.7f),
                        MeshPoint(0.85f, 0.95f, 0xFFB03A7A.toInt(), 0.65f)
                    )
                ), opacity = 0.8f
            ),
            ThemeLayer(
                "l2", BackgroundSpec(
                    BackgroundKind.VIGNETTE, listOf(stop(0f, 0xCC000000), stop(1f, 0xCC000000)),
                    centerX = 0.5f, centerY = 0.45f, radius = 0.9f
                ), opacity = 1f
            )
        )
    )

    /** Concentric grooves over a warm gradient, in the spirit of the player's record. */
    val groove = preset(
        "groove", "Surco", true,
        colors(0xFF0D0907, 0xFF241812, 0xFF1A110C, 0xFFE4B45B, 0xFFFFF4E0, 0xFFD5C2A5, 0x33FFFFFF, 0xFF140E0A, 0x66FFF4E0),
        listOf(
            ThemeLayer(
                "l1", BackgroundSpec(
                    BackgroundKind.RADIAL, listOf(stop(0f, 0xFF6B3A1E), stop(1f, 0x006B3A1E)),
                    centerX = 1f, centerY = 0f, radius = 1.1f
                ), opacity = 0.9f
            ),
            ThemeLayer(
                "l2", BackgroundSpec(
                    BackgroundKind.GROOVES, listOf(stop(0f, 0x40FFF4E0), stop(1f, 0x40FFF4E0)),
                    centerX = 1f, centerY = 0f, radius = 1.2f
                ), opacity = 1f
            ),
            ThemeLayer(
                "l3", BackgroundSpec(
                    BackgroundKind.GRAIN, listOf(stop(0f, 0x30FFFFFF), stop(1f, 0x30FFFFFF)), radius = 1f
                ), opacity = 1f
            )
        )
    )

    val all: List<CustomTheme> = listOf(midnight, sunset, aurora, nebula, groove, paper)

    /** What an unknown or deleted theme id falls back to. */
    val default: CustomTheme get() = midnight
}
