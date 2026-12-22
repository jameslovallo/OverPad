package com.example.data

import com.example.model.AppPresetBinding
import com.example.model.ControlType
import com.example.model.ControllerPreset
import com.example.model.GridSnapper
import com.example.model.MAX_CONTROL_ICONS
import com.example.model.SPRINT_BUTTON_CONTROLS
import com.example.model.isValidAdsBinding
import com.example.xinput.TouchMouseLookFilter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi

@JsonClass(generateAdapter = true)
data class AppPresetBackupBinding(
    val packageName: String,
    val appLabel: String,
    val presetId: String
)

@JsonClass(generateAdapter = true)
data class OverPadProfileBackup(
    val formatVersion: Int = ProfileBackupCodec.CURRENT_VERSION,
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val presets: List<ControllerPreset>,
    val bindings: List<AppPresetBackupBinding> = emptyList(),
    val defaultPresetId: String? = null
)

data class ProfileImportResult(
    val importedPresetsCount: Int,
    val importedBindingsCount: Int,
    val restoredDefaultPresetId: String?
)

object ProfileBackupCodec {
    const val CURRENT_VERSION = 1

    private val moshi: Moshi = Moshi.Builder().build()
    private val backupAdapter = moshi.adapter(OverPadProfileBackup::class.java).indent("  ")
    private val singlePresetAdapter = moshi.adapter(ControllerPreset::class.java).indent("  ")

    fun encodeBackup(
        presets: List<ControllerPreset>,
        bindings: List<AppPresetBinding> = emptyList(),
        defaultPresetId: String? = null,
        exportedAtEpochMs: Long = System.currentTimeMillis()
    ): String {
        val payload = OverPadProfileBackup(
            formatVersion = CURRENT_VERSION,
            exportedAtEpochMs = exportedAtEpochMs,
            presets = presets.map(::normalizePreset),
            bindings = bindings.map {
                AppPresetBackupBinding(
                    packageName = it.packageName,
                    appLabel = it.appLabel,
                    presetId = it.presetId
                )
            },
            defaultPresetId = defaultPresetId
        )
        return backupAdapter.toJson(payload)
    }

    fun encodeSinglePreset(
        preset: ControllerPreset,
        exportedAtEpochMs: Long = System.currentTimeMillis()
    ): String {
        val normalized = normalizePreset(preset)
        return encodeBackup(
            presets = listOf(normalized),
            bindings = emptyList(),
            defaultPresetId = normalized.id,
            exportedAtEpochMs = exportedAtEpochMs
        )
    }

    fun decodeBackup(json: String): OverPadProfileBackup {
        val trimmed = json.trim().replace("\"TOUCH_INTERACT\"", "\"USE\"")
        require(trimmed.isNotEmpty()) { "Profile backup file is empty." }

        val parsedBackup = runCatching { backupAdapter.fromJson(trimmed) }.getOrNull()
        if (parsedBackup != null && parsedBackup.presets.isNotEmpty()) {
            return parsedBackup.copy(
                presets = parsedBackup.presets.map(::normalizePreset)
            )
        }

        val singlePreset = runCatching { singlePresetAdapter.fromJson(trimmed) }.getOrNull()
        if (singlePreset != null && singlePreset.name.isNotBlank() && singlePreset.controls.isNotEmpty()) {
            return OverPadProfileBackup(
                formatVersion = CURRENT_VERSION,
                presets = listOf(normalizePreset(singlePreset)),
                bindings = emptyList(),
                defaultPresetId = singlePreset.id
            )
        }

        throw IllegalArgumentException("File is not a valid OverPad profile backup.")
    }

    fun normalizePreset(preset: ControllerPreset): ControllerPreset {
        return preset.copy(
            name = preset.name.trim().ifBlank { "Imported Profile" },
            opacity = preset.opacity.coerceIn(GridSnapper.MIN_OPACITY, GridSnapper.MAX_OPACITY),
            gridRows = preset.gridRows.coerceIn(GridSnapper.MIN_GRID_ROWS, GridSnapper.MAX_GRID_ROWS),
            leftTouchSplit = GridSnapper.snapTouchSplit(preset.leftTouchSplit),
            fpsLookSensitivity = preset.fpsLookSensitivity.coerceIn(
                TouchMouseLookFilter.MIN_SENSITIVITY,
                TouchMouseLookFilter.MAX_SENSITIVITY
            ),
            sprintButton = preset.sprintButton?.takeIf { it in SPRINT_BUTTON_CONTROLS },
            controls = preset.controls.map { placement ->
                val mainIcons = if (placement.type == ControlType.DPAD) {
                    emptyList()
                } else {
                    listOfNotNull(
                        placement.icon,
                        placement.icon2,
                        placement.icon3,
                        placement.icon4
                    ).take(MAX_CONTROL_ICONS)
                }
                placement.copy(
                    xFraction = placement.xFraction.coerceIn(0.03f, 0.97f),
                    yFraction = placement.yFraction.coerceIn(0.04f, 0.96f),
                    scale = placement.scale.coerceIn(GridSnapper.MIN_SCALE, GridSnapper.MAX_SCALE),
                    adsButton = placement.adsButton?.takeIf {
                        isValidAdsBinding(placement.type, it)
                    },
                    icon = mainIcons.getOrNull(0),
                    icon2 = mainIcons.getOrNull(1),
                    icon3 = mainIcons.getOrNull(2),
                    icon4 = mainIcons.getOrNull(3),
                    dpadUpIcon = if (placement.type == ControlType.DPAD) placement.dpadUpIcon ?: placement.dpadUpIcon2 else null,
                    dpadUpIcon2 = if (placement.type == ControlType.DPAD) placement.dpadUpIcon2.takeIf { placement.dpadUpIcon != null } else null,
                    dpadDownIcon = if (placement.type == ControlType.DPAD) placement.dpadDownIcon ?: placement.dpadDownIcon2 else null,
                    dpadDownIcon2 = if (placement.type == ControlType.DPAD) placement.dpadDownIcon2.takeIf { placement.dpadDownIcon != null } else null,
                    dpadLeftIcon = if (placement.type == ControlType.DPAD) placement.dpadLeftIcon ?: placement.dpadLeftIcon2 else null,
                    dpadLeftIcon2 = if (placement.type == ControlType.DPAD) placement.dpadLeftIcon2.takeIf { placement.dpadLeftIcon != null } else null,
                    dpadRightIcon = if (placement.type == ControlType.DPAD) placement.dpadRightIcon ?: placement.dpadRightIcon2 else null,
                    dpadRightIcon2 = if (placement.type == ControlType.DPAD) placement.dpadRightIcon2.takeIf { placement.dpadRightIcon != null } else null
                )
            }
        )
    }
}
