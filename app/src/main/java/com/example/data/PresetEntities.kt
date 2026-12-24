package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.model.ControlPlacement
import com.example.model.ControllerPreset
import com.example.model.ControllerTheme
import com.example.model.PresetCategory
import com.example.xinput.TouchMouseLookFilter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi

@JsonClass(generateAdapter = true)
data class ControlPlacementListWrapper(
    val items: List<ControlPlacement>
)

@Entity(tableName = "presets")
data class PresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val category: String,
    val isBuiltIn: Boolean,
    val opacity: Float,
    val theme: String = "XBOX",
    val leftTouchSplit: Float = 0.5f,
    val leftMoveZoneEnabled: Boolean = false,
    val fpsRightZoneEnabled: Boolean,
    val fpsLookSensitivity: Float,
    val triggerDragAimEnabled: Boolean,
    val triggerDragMode: String,
    val triggerDragRadiusDp: Float,
    val invertRightY: Boolean,
    val controlsJson: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val sprintButton: String? = null
)

@Entity(
    tableName = "app_bindings",
    primaryKeys = ["packageName", "activityClassName"]
)
data class AppBindingEntity(
    val packageName: String,
    val activityClassName: String = "",
    val appLabel: String,
    val presetId: String,
    val updatedAt: Long = System.currentTimeMillis()
)

object PresetJsonMapper {
    private val moshi: Moshi = Moshi.Builder().build()
    private val adapter = moshi.adapter(ControlPlacementListWrapper::class.java)

    fun toJson(controls: List<ControlPlacement>): String {
        return adapter.toJson(ControlPlacementListWrapper(controls))
    }

    fun fromJson(json: String): List<ControlPlacement> {
        return runCatching {
            (adapter.fromJson(json)?.items ?: emptyList())
                .map { com.example.model.GridSnapper.normalizePlacement(it) }
        }.getOrDefault(emptyList())
    }
}

fun PresetEntity.toDomain(): ControllerPreset {
    val parsedCategory = runCatching { PresetCategory.valueOf(category) }
        .getOrDefault(PresetCategory.CUSTOM)
    return ControllerPreset(
        id = id,
        name = name,
        description = description,
        category = parsedCategory,
        isBuiltIn = isBuiltIn,
        opacity = opacity,
        theme = runCatching { ControllerTheme.valueOf(theme) }
            .getOrDefault(ControllerTheme.XBOX),
        leftTouchSplit = com.example.model.GridSnapper.snapTouchSplit(leftTouchSplit),
        leftMoveZoneEnabled = leftMoveZoneEnabled,
        fpsRightZoneEnabled = fpsRightZoneEnabled,
        fpsLookSensitivity = fpsLookSensitivity.coerceIn(
            TouchMouseLookFilter.MIN_SENSITIVITY,
            TouchMouseLookFilter.MAX_SENSITIVITY
        ),
        triggerDragAimEnabled = triggerDragAimEnabled,
        invertRightY = invertRightY,
        sprintButton = sprintButton?.let { name ->
            runCatching { com.example.model.ControlType.valueOf(name) }.getOrNull()
        },
        controls = PresetJsonMapper.fromJson(controlsJson)
    )
}

fun ControllerPreset.toEntity(): PresetEntity = PresetEntity(
    id = id,
    name = name,
    description = description,
    category = category.name,
    isBuiltIn = isBuiltIn,
    opacity = opacity,
    theme = this.theme.name,
    leftTouchSplit = com.example.model.GridSnapper.snapTouchSplit(leftTouchSplit),
    leftMoveZoneEnabled = leftMoveZoneEnabled,
    fpsRightZoneEnabled = fpsRightZoneEnabled,
    fpsLookSensitivity = fpsLookSensitivity.coerceIn(
        TouchMouseLookFilter.MIN_SENSITIVITY,
        TouchMouseLookFilter.MAX_SENSITIVITY
    ),
    triggerDragAimEnabled = triggerDragAimEnabled,
    triggerDragMode = "SWIPE_LOOK",
    triggerDragRadiusDp = 56f,
    invertRightY = invertRightY,
    controlsJson = PresetJsonMapper.toJson(
        controls.map { com.example.model.GridSnapper.normalizePlacement(it) }
    ),
    updatedAt = System.currentTimeMillis(),
    sprintButton = sprintButton?.name
)

class OverPadTypeConverters {
    @TypeConverter
    fun fromStringList(value: List<ControlPlacement>): String = PresetJsonMapper.toJson(value)

    @TypeConverter
    fun toStringList(value: String): List<ControlPlacement> = PresetJsonMapper.fromJson(value)
}
