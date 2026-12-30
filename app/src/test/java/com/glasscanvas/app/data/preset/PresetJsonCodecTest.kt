package com.glasscanvas.app.data.preset

import com.glasscanvas.app.domain.model.ModuleBounds
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.template.BuiltInTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetJsonCodecTest {

    @Test
    fun roundTrip_preservesPresetContentAndSanitizesBuiltInFlag() {
        val original = BuiltInTemplates.defaultPreset(nowEpochMs = 1_700_000_000_000L)
        val encoded = PresetJsonCodec.encode(original)
        val result = PresetJsonCodec.decode(encoded)

        assertTrue(result is PresetDecodeResult.Success)
        val decoded = (result as PresetDecodeResult.Success).preset
        assertEquals(original.id, decoded.id)
        assertEquals(original.name, decoded.name)
        assertEquals(PresetConfig.CURRENT_SCHEMA_VERSION, decoded.schemaVersion)
        assertFalse(decoded.isBuiltIn)
        assertEquals(original.compactModules.size, decoded.compactModules.size)
        assertEquals(original.expandedModules.size, decoded.expandedModules.size)
        assertEquals(original.theme, decoded.theme)
        assertEquals(original.background, decoded.background)
    }

    @Test
    fun decode_ignoresUnknownFieldsForForwardCompatibility() {
        val raw = """
            {
              "id": "custom-1",
              "name": "Future Preset",
              "schemaVersion": 1,
              "futureExperimentalFlag": true,
              "nestedUnknown": { "foo": "bar" },
              "compactModules": [
                {
                  "id": "m1",
                  "type": "CLOCK",
                  "bounds": { "x": 0.1, "y": 0.1, "width": 0.8, "height": 0.2 },
                  "unknownModuleField": 42
                }
              ],
              "expandedModules": []
            }
        """.trimIndent()

        val result = PresetJsonCodec.decode(raw)
        assertTrue(result is PresetDecodeResult.Success)
        val preset = (result as PresetDecodeResult.Success).preset
        assertEquals("custom-1", preset.id)
        assertEquals("Future Preset", preset.name)
        assertEquals(1, preset.compactModules.size)
    }

    @Test
    fun decode_rejectsMalformedJsonAndUnsupportedSchemaVersion() {
        val malformed = PresetJsonCodec.decode("{ not valid json")
        assertTrue(malformed is PresetDecodeResult.Failure)

        val empty = PresetJsonCodec.decode("   ")
        assertTrue(empty is PresetDecodeResult.Failure)

        val unsupportedVersion = PresetJsonCodec.decode(
            """{"id":"x","name":"Bad","schemaVersion":99,"compactModules":[],"expandedModules":[]}"""
        )
        assertTrue(unsupportedVersion is PresetDecodeResult.Failure)
        assertTrue((unsupportedVersion as PresetDecodeResult.Failure).reason.contains("schemaVersion"))
    }

    @Test
    fun decode_rejectsDuplicateModuleIdsAndClampsOutOfRangeBounds() {
        val dup = PresetConfig(
            id = "dup-1",
            name = "Dup",
            compactModules = listOf(
                ModuleInstance(id = "same", type = ModuleType.CLOCK, bounds = ModuleBounds(0.1f, 0.1f, 0.5f, 0.2f)),
                ModuleInstance(id = "same", type = ModuleType.WEATHER, bounds = ModuleBounds(0.2f, 0.4f, 0.5f, 0.2f))
            )
        )
        val dupResult = PresetJsonCodec.decode(PresetJsonCodec.encode(dup))
        assertTrue(dupResult is PresetDecodeResult.Failure)

        val outOfRange = """
            {
              "id": "bounds-1",
              "name": "Bounds Test",
              "schemaVersion": 1,
              "compactModules": [
                {
                  "id": "m-clamp",
                  "type": "CLOCK",
                  "bounds": { "x": -0.5, "y": 2.0, "width": 0.4, "height": 0.2 }
                }
              ],
              "expandedModules": []
            }
        """.trimIndent()
        val clamped = (PresetJsonCodec.decode(outOfRange) as PresetDecodeResult.Success).preset
        val bounds = clamped.compactModules.first().bounds
        assertEquals(0f, bounds.x, 0.001f)
        assertEquals(0.8f, bounds.y, 0.001f)
    }

    @Test
    fun `decode refuses endlessly nested folders without crashing`() {
        fun presetWithFolders(levels: Int): String {
            val open = """{"id":"f","label":"f","itemType":"FOLDER","folderItems":[""".repeat(levels)
            val items = open + """{"id":"leaf","label":"leaf"}""" + "]}".repeat(levels)
            return """{"id":"n","name":"[[[{{{ \" [","compactModules":[{"id":"q","type":"QUICK_DOCK",""" +
                """"bounds":{"x":0.1,"y":0.4,"width":0.8,"height":0.2},"config":{"items":[$items]}}]}"""
        }

        val nested = PresetJsonCodec.decode(presetWithFolders(20))
        assertTrue(nested.toString(), nested is PresetDecodeResult.Success)
        assertTrue(PresetJsonCodec.decode(presetWithFolders(4_000)) is PresetDecodeResult.Failure)
    }
}
