package com.glasscanvas.app.data.preset

import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.PresetConfig
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

sealed interface PresetDecodeResult {
    data class Success(val preset: PresetConfig) : PresetDecodeResult
    data class Failure(val reason: String) : PresetDecodeResult
}

object PresetJsonCodec {
    private const val MAX_JSON_BYTES = 512 * 1024
    private const val MAX_MODULES_PER_PROFILE = 64

    /** Far deeper than the editor can build, and far shallower than what exhausts the stack. */
    private const val MAX_NESTING_DEPTH = 64

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun encode(preset: PresetConfig): String {
        val normalized = preset.copy(
            schemaVersion = PresetConfig.CURRENT_SCHEMA_VERSION,
            compactModules = sanitizeModules(preset.compactModules),
            expandedModules = sanitizeModules(preset.expandedModules)
        )
        return json.encodeToString(normalized)
    }

    fun decode(rawJson: String): PresetDecodeResult {
        if (rawJson.isBlank()) {
            return PresetDecodeResult.Failure("Preset JSON is empty.")
        }
        if (rawJson.length > MAX_JSON_BYTES) {
            return PresetDecodeResult.Failure("Preset JSON exceeds the 512 KB size limit.")
        }

        if (exceedsNestingDepth(rawJson)) {
            return PresetDecodeResult.Failure("This preset has too many folders inside folders to import.")
        }

        val parsed = try {
            json.decodeFromString<PresetConfig>(rawJson)
        } catch (ex: SerializationException) {
            return PresetDecodeResult.Failure("Invalid preset JSON: ${ex.message ?: "malformed payload"}")
        } catch (ex: IllegalArgumentException) {
            return PresetDecodeResult.Failure("Invalid preset data: ${ex.message ?: "illegal value"}")
        }

        return validateAndSanitize(parsed)
    }

    /** Counts open brackets outside strings, so a hostile file is refused before it is parsed. */
    private fun exceedsNestingDepth(rawJson: String): Boolean {
        var depth = 0
        var inString = false
        var isEscaped = false
        for (c in rawJson) {
            when {
                isEscaped -> isEscaped = false
                inString -> if (c == '\\') isEscaped = true else if (c == '"') inString = false
                c == '"' -> inString = true
                c == '{' || c == '[' -> if (++depth > MAX_NESTING_DEPTH) return true
                c == '}' || c == ']' -> depth--
            }
        }
        return false
    }

    private fun validateAndSanitize(preset: PresetConfig): PresetDecodeResult {
        if (preset.schemaVersion < 1 || preset.schemaVersion > PresetConfig.CURRENT_SCHEMA_VERSION) {
            return PresetDecodeResult.Failure(
                "Unsupported preset schemaVersion=${preset.schemaVersion} " +
                    "(supported: 1..${PresetConfig.CURRENT_SCHEMA_VERSION})."
            )
        }
        if (preset.id.isBlank()) {
            return PresetDecodeResult.Failure("Preset id must not be blank.")
        }
        if (preset.name.isBlank()) {
            return PresetDecodeResult.Failure("Preset name must not be blank.")
        }
        if (preset.compactModules.size > MAX_MODULES_PER_PROFILE ||
            preset.expandedModules.size > MAX_MODULES_PER_PROFILE
        ) {
            return PresetDecodeResult.Failure(
                "Preset exceeds maximum of $MAX_MODULES_PER_PROFILE modules per screen profile."
            )
        }
        val duplicateCompact = hasDuplicateModuleIds(preset.compactModules)
        val duplicateExpanded = hasDuplicateModuleIds(preset.expandedModules)
        if (duplicateCompact || duplicateExpanded) {
            return PresetDecodeResult.Failure("Preset contains duplicate module IDs.")
        }

        val sanitized = preset.copy(
            name = preset.name.trim(),
            isBuiltIn = false,
            compactModules = sanitizeModules(preset.compactModules),
            expandedModules = sanitizeModules(preset.expandedModules)
        )
        return PresetDecodeResult.Success(sanitized)
    }

    private fun hasDuplicateModuleIds(modules: List<ModuleInstance>): Boolean {
        val seen = HashSet<String>(modules.size)
        return modules.any { it.id.isBlank() || !seen.add(it.id) }
    }

    private fun sanitizeModules(modules: List<ModuleInstance>): List<ModuleInstance> =
        modules.map { module ->
            module.copy(
                bounds = module.bounds.clamped(),
                pageIndex = module.pageIndex.coerceAtLeast(0)
            )
        }
}
