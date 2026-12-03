package com.crowleysimon.panel.settings

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import com.crowleysimon.family.ui.prefs.FamilyPreferencesContract

/**
 * Exported read-only ContentProvider exposing family-wide appearance defaults
 * (theme mode and hint bar style) to sibling family apps.
 *
 * Reads from the synchronous SharedPreferences mirror ([FAMILY_PREFS_SNAPSHOT_NAME])
 * so Binder threads never block on DataStore I/O.
 */
class FamilyPreferencesProvider : ContentProvider() {

    private val uriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
        addURI(FamilyPreferencesContract.AUTHORITY, FamilyPreferencesContract.PATH_PREFS, CODE_PREFS)
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        if (uriMatcher.match(uri) != CODE_PREFS) return null
        val ctx = context ?: return null
        val (themeMode, hintBarStyle) = readFamilyPreferencesSnapshot(ctx)

        val columns: Array<String> = if (projection.isNullOrEmpty()) {
            FamilyPreferencesContract.PROJECTION
        } else {
            Array(projection.size) { projection[it] }
        }
        val row = Array<Any?>(columns.size) { index ->
            when (columns[index]) {
                FamilyPreferencesContract.COL_THEME_MODE -> themeMode
                FamilyPreferencesContract.COL_HINT_BAR_STYLE -> hintBarStyle
                else -> null
            }
        }
        return MatrixCursor(columns, 1).apply {
            addRow(row)
            setNotificationUri(ctx.contentResolver, FamilyPreferencesContract.CONTENT_URI)
        }
    }

    override fun getType(uri: Uri): String? = when (uriMatcher.match(uri)) {
        CODE_PREFS -> MIME_TYPE_PREFS
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException(READ_ONLY_MESSAGE)

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException(READ_ONLY_MESSAGE)

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException(READ_ONLY_MESSAGE)

    private companion object {
        const val CODE_PREFS = 1
        const val MIME_TYPE_PREFS = "vnd.android.cursor.item/vnd.com.crowleysimon.panel.familyprefs"
        const val READ_ONLY_MESSAGE = "Read-only provider"
    }
}
