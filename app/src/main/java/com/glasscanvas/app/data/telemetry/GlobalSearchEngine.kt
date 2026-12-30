package com.glasscanvas.app.data.telemetry

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.glasscanvas.app.data.storageWrite
import com.glasscanvas.app.engine.BalLaunchHelper
import java.io.File
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.net.URLEncoder
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private val Context.searchHistoryDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "glasscanvas_search_history"
)

data class SearchFileResult(
    val displayName: String,
    val folderSubtitle: String,
    val extensionBadge: String,
    val mimeType: String,
    val contentUri: Uri,
    val dedupKey: String
)

data class GlobalSearchResults(
    val mathResult: String? = null,
    val isDirectUrl: Boolean = false,
    val apps: List<InstalledAppEntry> = emptyList(),
    val files: List<SearchFileResult> = emptyList()
)

class GlobalSearchEngine(
    context: Context,
    private val quickDockResolver: QuickDockResolver
) {
    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedApps: List<InstalledAppEntry>? = null

    val recentQueriesFlow: Flow<List<String>> = appContext.searchHistoryDataStore.data.map { prefs ->
        prefs[KEY_RECENT_QUERIES]?.let(::decodeQueries).orEmpty()
    }

    suspend fun search(query: String): GlobalSearchResults = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext GlobalSearchResults()

        val mathResult = evaluateMathOrNull(trimmed)
        val directUrl = isDirectUrl(trimmed)
        val apps = rankApps(getOrLoadApps(), trimmed)
        val files = searchFiles(trimmed)

        GlobalSearchResults(
            mathResult = mathResult,
            isDirectUrl = directUrl,
            apps = apps,
            files = files
        )
    }

    suspend fun recordQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        editHistory { prefs ->
            val current = prefs[KEY_RECENT_QUERIES]?.let(::decodeQueries).orEmpty()
            val updated = (listOf(trimmed) + current.filterNot { it.equals(trimmed, ignoreCase = true) })
                .take(MAX_RECENT_QUERIES)
            prefs[KEY_RECENT_QUERIES] = json.encodeToString(updated)
        }
    }

    suspend fun clearHistory() {
        editHistory { it.remove(KEY_RECENT_QUERIES) }
    }

    private suspend fun editHistory(transform: (MutablePreferences) -> Unit) {
        storageWrite { appContext.searchHistoryDataStore.edit { transform(it) } }
    }

    fun launchWebSearchOrUrl(query: String): Boolean {
        val targetUri = buildWebIntentUri(query) ?: return false
        val chromeIntent = Intent(Intent.ACTION_VIEW, targetUri.toUri()).apply {
            setPackage(CHROME_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (BalLaunchHelper.startActivitySafely(appContext, chromeIntent)) {
            return true
        }
        val fallbackIntent = Intent(Intent.ACTION_VIEW, targetUri.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return BalLaunchHelper.startActivitySafely(appContext, fallbackIntent)
    }

    fun launchApp(packageName: String): Boolean {
        val intent = quickDockResolver.buildLaunchIntent(packageName) ?: return false
        return BalLaunchHelper.startActivitySafely(appContext, intent)
    }

    fun openFile(file: SearchFileResult): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(file.contentUri, file.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return BalLaunchHelper.startActivitySafely(appContext, intent)
    }

    fun getOrLoadApps(forceRefresh: Boolean = false): List<InstalledAppEntry> {
        val existing = cachedApps
        if (!forceRefresh && existing != null) return existing
        return quickDockResolver.listLaunchableApps().also { cachedApps = it }
    }

    private fun searchFiles(query: String): List<SearchFileResult> {
        val results = mutableListOf<SearchFileResult>()
        val seenKeys = HashSet<String>()

        queryMediaStore(query, results, seenKeys)

        if (Environment.isExternalStorageManager()) {
            queryExternalStorageBfs(query, results, seenKeys)
        }

        return results
    }

    private fun queryMediaStore(
        query: String,
        out: MutableList<SearchFileResult>,
        seenKeys: MutableSet<String>
    ) {
        val uri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.RELATIVE_PATH
        )
        val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$query%")
        val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

        runCatching {
            appContext.contentResolver.query(
                uri,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.RELATIVE_PATH)

                var count = 0
                while (cursor.moveToNext() && count < MAX_MEDIASTORE_RESULTS) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: continue
                    val relPath = cursor.getString(pathCol).orEmpty().trimEnd('/')
                    val mime = cursor.getString(mimeCol)?.takeIf { it.isNotBlank() }
                        ?: mimeTypeForName(name)
                    val key = "${relPath.lowercase()}/${name.lowercase()}"
                    if (!seenKeys.add(key)) continue

                    out += SearchFileResult(
                        displayName = name,
                        folderSubtitle = relPath.ifBlank { "Device Storage" },
                        extensionBadge = extensionBadgeFor(name),
                        mimeType = mime,
                        contentUri = ContentUris.withAppendedId(uri, id),
                        dedupKey = key
                    )
                    count++
                }
            }
        }
    }

    private fun queryExternalStorageBfs(
        query: String,
        out: MutableList<SearchFileResult>,
        seenKeys: MutableSet<String>
    ) {
        val root = runCatching { Environment.getExternalStorageDirectory() }.getOrNull() ?: return
        if (!root.exists() || !root.isDirectory) return

        val lowerQuery = query.lowercase()
        val rootPath = root.absolutePath.trimEnd('/')
        val queue = ArrayDeque<Pair<File, Int>>()
        val priorityDirs = listOf("Download", "Downloads", "Documents", "Projects", "APKs")
        val initialChildren = root.listFiles().orEmpty()
        val orderedRoots = initialChildren.sortedByDescending { child ->
            priorityDirs.any { it.equals(child.name, ignoreCase = true) }
        }
        orderedRoots.forEach { child ->
            if (!child.name.startsWith(".")) {
                queue.addLast(child to 1)
            }
        }

        var bfsCount = 0
        while (queue.isNotEmpty() && bfsCount < MAX_BFS_RESULTS) {
            val (file, depth) = queue.removeFirst()
            if (file.isDirectory) {
                if (depth < MAX_BFS_DEPTH && !file.name.equals("Android", ignoreCase = true)) {
                    file.listFiles().orEmpty().forEach { child ->
                        if (!child.name.startsWith(".")) {
                            queue.addLast(child to (depth + 1))
                        }
                    }
                }
                continue
            }

            val name = file.name
            if (!name.lowercase().contains(lowerQuery)) continue

            val parentRel = file.parentFile?.absolutePath
                ?.removePrefix(rootPath)
                ?.trim('/')
                .orEmpty()
            val key = "${parentRel.lowercase()}/${name.lowercase()}"
            if (!seenKeys.add(key)) continue

            val contentUri = runCatching {
                FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.fileprovider",
                    file
                )
            }.getOrNull() ?: continue

            out += SearchFileResult(
                displayName = name,
                folderSubtitle = parentRel.ifBlank { "Internal Storage" },
                extensionBadge = extensionBadgeFor(name),
                mimeType = mimeTypeForName(name),
                contentUri = contentUri,
                dedupKey = key
            )
            bfsCount++
        }
    }

    private fun decodeQueries(raw: String): List<String> = runCatching {
        json.decodeFromString<List<String>>(raw)
    }.getOrDefault(emptyList())

    companion object {
        private const val CHROME_PACKAGE = "com.android.chrome"
        private const val MAX_RECENT_QUERIES = 8
        private const val MAX_MEDIASTORE_RESULTS = 20
        private const val MAX_BFS_RESULTS = 15
        private const val MAX_BFS_DEPTH = 3
        private const val MAX_MATH_DEPTH = 64
        private const val MAX_PLAIN_RESULT = 1e15
        private const val MIN_PLAIN_RESULT = 1e-6
        private const val SCIENTIFIC_DIGITS = 10
        private val KEY_RECENT_QUERIES = stringPreferencesKey("recent_search_queries_json")
        private val DOMAIN_TLD_REGEX = Regex(
            """^[a-zA-Z0-9-]+(\.[a-zA-Z0-9-]+)+(/.*)?$"""
        )

        fun isDirectUrl(query: String): Boolean {
            val trimmed = query.trim()
            if (trimmed.isEmpty() || trimmed.contains(' ')) return false
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return trimmed.length > 8
            }
            return DOMAIN_TLD_REGEX.matches(trimmed)
        }

        fun buildWebIntentUri(query: String): String? {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return null
            if (isDirectUrl(trimmed)) {
                return if (trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true)
                ) {
                    trimmed
                } else {
                    "https://$trimmed"
                }
            }
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            return "https://www.google.com/search?q=$encoded"
        }

        fun rankApps(
            apps: List<InstalledAppEntry>,
            query: String,
            limit: Int = 12
        ): List<InstalledAppEntry> {
            val q = query.trim().lowercase()
            if (q.isEmpty()) return emptyList()
            val startsWith = mutableListOf<InstalledAppEntry>()
            val contains = mutableListOf<InstalledAppEntry>()
            for (app in apps) {
                val labelLower = app.label.lowercase()
                val pkgLower = app.packageName.lowercase()
                when {
                    labelLower.startsWith(q) -> startsWith += app
                    labelLower.contains(q) || pkgLower.contains(q) -> contains += app
                }
            }
            return (startsWith + contains).take(limit)
        }

        fun evaluateMathOrNull(query: String): String? {
            val expr = query.trim()
            if (expr.isEmpty()) return null
            val parser = MathParser(expr)
            val value = parser.parseExpressionOrNull() ?: return null
            if (parser.hasRemaining() || parser.binaryOpCount == 0) return null
            if (!value.isFinite()) return null
            return formatMathResult(value)
        }

        /** Powers reach sizes where plain digits would be endless, wrong or rounded to zero. */
        private fun formatMathResult(value: Double): String {
            val size = abs(value)
            if (size != 0.0 && (size >= MAX_PLAIN_RESULT || size < MIN_PLAIN_RESULT)) {
                return BigDecimal.valueOf(value)
                    .round(MathContext(SCIENTIFIC_DIGITS))
                    .stripTrailingZeros()
                    .toString()
            }
            return BigDecimal.valueOf(value)
                .setScale(8, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString()
        }

        private fun extensionBadgeFor(name: String): String {
            val ext = name.substringAfterLast('.', "").uppercase()
            return if (ext.isNotBlank() && ext.length <= 5) ext else "FILE"
        }

        private fun mimeTypeForName(name: String): String {
            val ext = name.substringAfterLast('.', "").lowercase()
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        }
    }

    private class MathParser(private val input: String) {
        private var pos = 0
        private var depth = 0
        var binaryOpCount = 0
            private set

        fun hasRemaining(): Boolean {
            skipWhitespace()
            return pos < input.length
        }

        fun parseExpressionOrNull(): Double? {
            var left = parseTermOrNull() ?: return null
            while (true) {
                skipWhitespace()
                if (pos >= input.length) break
                val op = input[pos]
                if (op != '+' && op != '-') break
                pos++
                binaryOpCount++
                val right = parseTermOrNull() ?: return null
                left = if (op == '+') left + right else left - right
            }
            return left
        }

        private fun parseTermOrNull(): Double? {
            var left = parseFactorOrNull() ?: return null
            while (true) {
                skipWhitespace()
                if (pos >= input.length) break
                val op = input[pos]
                val isImpliedMultiply = op == '('
                if (op != '*' && op != '/' && !isImpliedMultiply) break
                if (!isImpliedMultiply) pos++
                binaryOpCount++
                val right = parseFactorOrNull() ?: return null
                if (op == '/') {
                    if (right == 0.0) return null
                    left /= right
                } else {
                    left *= right
                }
            }
            return left
        }

        private fun parseFactorOrNull(): Double? {
            if (depth >= MAX_MATH_DEPTH) return null
            depth++
            return try {
                parseNestedFactorOrNull()
            } finally {
                depth--
            }
        }

        private fun parseNestedFactorOrNull(): Double? {
            skipWhitespace()
            if (pos >= input.length) return null
            val ch = input[pos]
            if (ch == '-') {
                pos++
                val inner = parseFactorOrNull() ?: return null
                return -inner
            }
            if (ch == '+') {
                pos++
                return parseFactorOrNull()
            }
            if (ch == '(') {
                pos++
                val inner = parseExpressionOrNull() ?: return null
                skipWhitespace()
                if (pos >= input.length || input[pos] != ')') return null
                pos++
                return parsePowerOrNull(inner)
            }
            return parseNumberOrNull()?.let(::parsePowerOrNull)
        }

        /** Powers bind tighter than a leading minus and group from the right: -2^2 is -4. */
        private fun parsePowerOrNull(base: Double): Double? {
            skipWhitespace()
            if (pos >= input.length || input[pos] != '^') return base
            pos++
            binaryOpCount++
            val exponent = parseFactorOrNull() ?: return null
            return base.pow(exponent)
        }

        private fun parseNumberOrNull(): Double? {
            skipWhitespace()
            val start = pos
            var hasDigit = false
            var hasDot = false
            while (pos < input.length) {
                val c = input[pos]
                if (c.isDigit()) {
                    hasDigit = true
                    pos++
                } else if (c == '.' && !hasDot) {
                    hasDot = true
                    pos++
                } else if (c == ',' && !hasDot && isThousandsSeparator(start)) {
                    pos++
                } else {
                    break
                }
            }
            if (!hasDigit) return null
            return input.substring(start, pos).replace(",", "").toDoubleOrNull()
        }

        /** A comma counts only between groups of three digits, as in 1,000,000. */
        private fun isThousandsSeparator(numberStart: Int): Boolean {
            val firstComma = input.indexOf(',', numberStart)
            val hasValidStart = firstComma - numberStart in 1..3 && (pos - firstComma) % 4 == 0
            val group = input.drop(pos + 1).takeWhile { it.isDigit() }
            return hasValidStart && group.length == 3
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) {
                pos++
            }
        }
    }
}
