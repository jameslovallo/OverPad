package com.example.model

object DefaultPresets {
    const val ID_FPS_PRO = "preset_fps_pro"
    const val ID_CONSOLE_FULL = "preset_console_full"

    val all: List<ControllerPreset> = listOf(
        fpsPro(),
        consoleFull()
    )

    fun byId(id: String): ControllerPreset? = all.firstOrNull { it.id == id }

    fun fpsPro(): ControllerPreset = ControllerPreset(
        id = ID_FPS_PRO,
        name = "FPS",
        description = "",
        category = PresetCategory.FPS,
        isBuiltIn = true,
        opacity = 0.7f,
        gridRows = 26,
        snapToGrid = true,
        leftMoveZoneEnabled = true,
        fpsRightZoneEnabled = true,
        fpsLookSensitivity = 5.0f,
        triggerDragAimEnabled = true,
        invertRightY = false,
        controls = listOf(
            ControlPlacement(ControlType.LEFT_STICK, 0.14f, 0.7f, scale = 1.0f, visible = false, toggleable = false),
            ControlPlacement(ControlType.RIGHT_STICK, 0.84f, 0.75f, scale = 1.0f, visible = false, toggleable = false),
            ControlPlacement(ControlType.DPAD, 0.068965524f, 0.26923075f, scale = 0.8f, visible = true, toggleable = false),
            ControlPlacement(ControlType.TRIGGER_LT, 0.93103445f, 0.8846154f, scale = 1.1f, visible = true, shape = ButtonShape.CIRCLE, toggleable = true),
            ControlPlacement(ControlType.TRIGGER_RT, 0.8275862f, 0.7307693f, scale = 1.5f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.BUTTON_LB, 0.068965524f, 0.07692307f, scale = 0.85f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.BUTTON_RB, 0.93103445f, 0.07692307f, scale = 0.85f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.BUTTON_A, 0.9137931f, 0.53846157f, scale = 1.1f, visible = true, shape = ButtonShape.CIRCLE, toggleable = false),
            ControlPlacement(ControlType.BUTTON_B, 0.94827586f, 0.38461536f, scale = 1.1f, visible = true, shape = ButtonShape.CIRCLE, toggleable = false),
            ControlPlacement(ControlType.BUTTON_X, 0.8448276f, 0.46153846f, scale = 1.1f, visible = true, shape = ButtonShape.CIRCLE, toggleable = false),
            ControlPlacement(ControlType.BUTTON_Y, 0.87931037f, 0.3076923f, scale = 1.1f, visible = true, shape = ButtonShape.CIRCLE, toggleable = false),
            ControlPlacement(ControlType.BUTTON_L3, 0.068965524f, 0.8846154f, scale = 1.1f, visible = true, shape = ButtonShape.CIRCLE, toggleable = false),
            ControlPlacement(ControlType.BUTTON_R3, 0.7241379f, 0.8846154f, scale = 1.1f, visible = true, shape = ButtonShape.CIRCLE, toggleable = false),
            ControlPlacement(ControlType.BUTTON_BACK, 0.43103448f, 0.8846154f, scale = 0.65000004f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.BUTTON_START, 0.5689655f, 0.8846154f, scale = 0.65000004f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.SETTINGS, 0.5f, 0.8846154f, scale = 0.90000004f, visible = true, shape = ButtonShape.CIRCLE, toggleable = false)
        )
    )

    fun consoleFull(): ControllerPreset = ControllerPreset(
        id = ID_CONSOLE_FULL,
        name = "XBOX",
        description = "",
        category = PresetCategory.CONSOLE,
        isBuiltIn = true,
        opacity = 0.80f,
        gridRows = GridSnapper.DEFAULT_GRID_ROWS,
        snapToGrid = true,
        fpsRightZoneEnabled = false,
        fpsLookSensitivity = 5.0f,
        triggerDragAimEnabled = true,
        controls = listOf(
            ControlPlacement(ControlType.LEFT_STICK, 0.14f, 0.50f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.DPAD, 0.28f, 0.75f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.RIGHT_STICK, 0.72f, 0.75f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_A, 0.86f, 0.70f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_B, 0.94f, 0.55f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_X, 0.78f, 0.55f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_Y, 0.86f, 0.40f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_LB, 0.12f, 0.20f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.TRIGGER_LT, 0.24f, 0.15f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_RB, 0.88f, 0.20f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.TRIGGER_RT, 0.76f, 0.15f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_L3, 0.08f, 0.80f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_R3, 0.92f, 0.85f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_BACK, 0.40f, 0.10f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_START, 0.60f, 0.10f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.SETTINGS, 0.50f, 0.10f, scale = 1.0f, visible = true)
        )
    )
}
