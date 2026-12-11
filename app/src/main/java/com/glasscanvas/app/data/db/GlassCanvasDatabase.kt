package com.glasscanvas.app.data.db

import android.content.Context
import androidx.room3.ColumnTypeConverter
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver
import com.glasscanvas.app.domain.model.BackgroundConfig
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.SnapSettings
import com.glasscanvas.app.domain.model.ThemeConfig
import kotlinx.serialization.json.Json

class GlassCanvasTypeConverters {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @ColumnTypeConverter
    fun encodeTheme(value: ThemeConfig): String = json.encodeToString(value)

    @ColumnTypeConverter
    fun decodeTheme(raw: String): ThemeConfig = json.decodeFromString(raw)

    @ColumnTypeConverter
    fun encodeBackground(value: BackgroundConfig): String = json.encodeToString(value)

    @ColumnTypeConverter
    fun decodeBackground(raw: String): BackgroundConfig = json.decodeFromString(raw)

    @ColumnTypeConverter
    fun encodeSnapSettings(value: SnapSettings): String = json.encodeToString(value)

    @ColumnTypeConverter
    fun decodeSnapSettings(raw: String): SnapSettings = json.decodeFromString(raw)

    @ColumnTypeConverter
    fun encodeModules(value: List<ModuleInstance>): String = json.encodeToString(value)

    @ColumnTypeConverter
    fun decodeModules(raw: String): List<ModuleInstance> = json.decodeFromString(raw)
}

@Database(
    entities = [PresetEntity::class],
    version = 1,
    exportSchema = true
)
@ColumnTypeConverters(GlassCanvasTypeConverters::class)
abstract class GlassCanvasDatabase : RoomDatabase() {
    abstract fun presetDao(): PresetDao

    companion object {
        private const val DB_NAME = "glasscanvas.db"

        fun create(context: Context): GlassCanvasDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                GlassCanvasDatabase::class.java,
                DB_NAME
            )
                .setDriver(AndroidSQLiteDriver())
                .build()
    }
}
