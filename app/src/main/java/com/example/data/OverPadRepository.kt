package com.example.data

import com.example.model.AppPresetBinding
import com.example.model.ControllerPreset
import com.example.model.DefaultPresets
import com.example.model.PresetCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

class OverPadRepository(
    private val dao: OverPadDao,
    private val preferences: OverPadPreferences
) {
    val presetsFlow: Flow<List<ControllerPreset>> = dao.observeAllPresets().map { entities ->
        entities.map { it.toDomain() }
    }

    val bindingsFlow: Flow<List<AppPresetBinding>> = dao.observeAllBindings().map { list ->
        list.map {
            AppPresetBinding(
                packageName = it.packageName,
                appLabel = it.appLabel,
                presetId = it.presetId,
                activityClassName = it.activityClassName.takeIf { className -> className.isNotBlank() }
            )
        }
    }

    val userSettingsFlow: Flow<OverPadUserSettings> = preferences.settingsFlow

    suspend fun ensureDefaultPresetsSeeded() {
        val existingIds = dao.getAllPresetsOnce().map { it.id }.toSet()
        val missingDefaults = DefaultPresets.all.filter { it.id !in existingIds }
        if (missingDefaults.isNotEmpty()) {
            dao.upsertPresets(missingDefaults.map { it.toEntity() })
        }
        val validIds = existingIds + missingDefaults.map { it.id }
        val currentDefaultId = preferences.settingsFlow.first().defaultPresetId
        if (currentDefaultId.isBlank() || currentDefaultId !in validIds) {
            preferences.setDefaultPresetId(DefaultPresets.ID_XBOX)
        }
    }

    suspend fun savePreset(preset: ControllerPreset) {
        dao.upsertPreset(preset.withOverlayMenuControl().toEntity())
    }

    suspend fun createCustomPresetFrom(source: ControllerPreset, newName: String): ControllerPreset {
        val custom = source.withOverlayMenuControl().copy(
            id = "preset_custom_${UUID.randomUUID().toString().take(8)}",
            name = newName.trim().ifBlank { "${source.name} Copy" },
            category = PresetCategory.CUSTOM,
            isBuiltIn = false
        )
        dao.upsertPreset(custom.toEntity())
        return custom
    }

    suspend fun deleteCustomPreset(presetId: String) {
        dao.deleteBindingsForPreset(presetId)
        dao.deleteCustomPreset(presetId)
    }

    suspend fun bindAppToPreset(
        packageName: String,
        appLabel: String,
        presetId: String,
        activityClassName: String? = null
    ) {
        dao.upsertBinding(
            AppBindingEntity(
                packageName = packageName,
                activityClassName = activityClassName?.trim().orEmpty(),
                appLabel = appLabel,
                presetId = presetId
            )
        )
    }

    suspend fun unbindApp(packageName: String, activityClassName: String? = null) {
        dao.deleteBinding(packageName, activityClassName?.trim().orEmpty())
    }

    suspend fun setDefaultPresetId(presetId: String) {
        preferences.setDefaultPresetId(presetId)
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        preferences.setHapticFeedback(enabled)
    }

    suspend fun setUdpBridge(enabled: Boolean, host: String, port: Int) {
        preferences.setUdpBridge(enabled, host, port)
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        preferences.setOnboardingCompleted(completed)
    }

    suspend fun setFpsAntiDeadzone(boost: Float) {
        preferences.setFpsAntiDeadzone(boost)
    }

    suspend fun setNotificationQuickActionEnabled(enabled: Boolean) {
        preferences.setNotificationQuickActionEnabled(enabled)
    }

    suspend fun setQsTileAdded(added: Boolean) {
        preferences.setQsTileAdded(added)
    }

    suspend fun getAllPresetsSnapshot(): List<ControllerPreset> {
        return dao.getAllPresetsOnce().map { it.toDomain() }
    }

    suspend fun exportProfilesJson(): String {
        val presets = dao.getAllPresetsOnce().map { it.toDomain() }
        val bindings = dao.getAllBindingsOnce().map {
            AppPresetBinding(
                packageName = it.packageName,
                appLabel = it.appLabel,
                presetId = it.presetId,
                activityClassName = it.activityClassName.takeIf { className -> className.isNotBlank() }
            )
        }
        val settings = preferences.settingsFlow.first()
        return ProfileBackupCodec.encodeBackup(
            presets = presets,
            bindings = bindings,
            defaultPresetId = settings.defaultPresetId
        )
    }

    suspend fun exportSinglePresetJson(presetId: String): String? {
        val preset = dao.getPresetById(presetId)?.toDomain() ?: return null
        return ProfileBackupCodec.encodeSinglePreset(preset)
    }

    suspend fun importProfilesJson(json: String): ProfileImportResult {
        val backup = ProfileBackupCodec.decodeBackup(json)
        val sanitizedPresets = backup.presets.map { preset ->
            val safeId = preset.id.trim().ifBlank { "preset_custom_${UUID.randomUUID().toString().take(8)}" }
            preset.withOverlayMenuControl().copy(
                id = safeId,
                isBuiltIn = false
            )
        }
        dao.upsertPresets(sanitizedPresets.map { it.toEntity() })

        val validPresetIds = (dao.getAllPresetsOnce().map { it.id } + sanitizedPresets.map { it.id }).toSet()
        val validBindings = backup.bindings.filter {
            it.packageName.isNotBlank() && it.presetId in validPresetIds
        }
        validBindings.forEach { binding ->
            dao.upsertBinding(
                AppBindingEntity(
                    packageName = binding.packageName,
                    activityClassName = binding.activityClassName?.trim().orEmpty(),
                    appLabel = binding.appLabel.ifBlank { binding.packageName },
                    presetId = binding.presetId
                )
            )
        }

        val restoredDefaultId = backup.defaultPresetId?.takeIf { it in validPresetIds }
            ?: sanitizedPresets.firstOrNull()?.id
        if (restoredDefaultId != null) {
            preferences.setDefaultPresetId(restoredDefaultId)
        }

        return ProfileImportResult(
            importedPresetsCount = sanitizedPresets.size,
            importedBindingsCount = validBindings.size,
            restoredDefaultPresetId = restoredDefaultId
        )
    }
}
