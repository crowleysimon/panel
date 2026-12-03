package com.crowleysimon.panel.settings

import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.family.ui.components.FamilyHintBarStyle
import com.crowleysimon.family.ui.prefs.FamilyPreferencesClient
import com.crowleysimon.family.ui.prefs.FamilyPreferencesContract
import com.crowleysimon.family.ui.prefs.FamilyThemeMode
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class FamilyPreferencesProviderTest {

    private lateinit var context: Context
    private lateinit var provider: FamilyPreferencesProvider

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(FAMILY_PREFS_SNAPSHOT_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        provider = Robolectric.setupContentProvider(
            FamilyPreferencesProvider::class.java,
            FamilyPreferencesContract.AUTHORITY,
        )
    }

    @Test
    fun queryReturnsDefaultThemeAndHintBarStyleInitially() {
        val cursor = provider.query(
            FamilyPreferencesContract.CONTENT_URI,
            FamilyPreferencesContract.PROJECTION,
            null,
            null,
            null,
        )
        assertNotNull(cursor)
        cursor!!.use {
            assertTrue(it.moveToFirst())
            val themeIdx = it.getColumnIndexOrThrow(FamilyPreferencesContract.COL_THEME_MODE)
            val hintIdx = it.getColumnIndexOrThrow(FamilyPreferencesContract.COL_HINT_BAR_STYLE)
            assertEquals("SYSTEM", it.getString(themeIdx))
            assertEquals("DEFAULT", it.getString(hintIdx))
        }
    }

    @Test
    fun settingsStoreUpdatesReflectInProviderAndFireNotifyChange() = runTest {
        val notifiedUris = mutableListOf<Uri>()
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                if (uri != null) notifiedUris += uri
            }
        }
        context.contentResolver.registerContentObserver(
            FamilyPreferencesContract.CONTENT_URI,
            true,
            observer,
        )

        val snapshot = AndroidFamilyPreferencesSnapshot(context)
        val store = SettingsStore(
            dataStore = createSettingsDataStore(context, backgroundScope, "prefs-provider-${UUID.randomUUID()}"),
            familySnapshot = snapshot,
        )

        store.setThemeMode(ThemeMode.DARK)
        store.setHintBarStyle(HintBarStyle.COMPACT)
        shadowOf(Looper.getMainLooper()).idle()

        val prefs = FamilyPreferencesClient.read(context)
        assertNotNull(prefs)
        assertEquals(FamilyThemeMode.DARK, prefs!!.themeMode)
        assertEquals(FamilyHintBarStyle.COMPACT, prefs.hintBarStyle)
        assertTrue(
            "expected notifyChange on ${FamilyPreferencesContract.CONTENT_URI}, got $notifiedUris",
            notifiedUris.size >= 2,
        )

        context.contentResolver.unregisterContentObserver(observer)
    }

    @Test
    fun unknownUriReturnsNull() {
        val unknown = Uri.parse("content://${FamilyPreferencesContract.AUTHORITY}/other")
        assertNull(provider.query(unknown, null, null, null, null))
        assertNull(provider.getType(unknown))
    }

    @Test
    fun writeMethodsThrowUnsupportedOperationException() {
        assertThrows(UnsupportedOperationException::class.java) {
            provider.insert(FamilyPreferencesContract.CONTENT_URI, ContentValues())
        }
        assertThrows(UnsupportedOperationException::class.java) {
            provider.update(FamilyPreferencesContract.CONTENT_URI, ContentValues(), null, null)
        }
        assertThrows(UnsupportedOperationException::class.java) {
            provider.delete(FamilyPreferencesContract.CONTENT_URI, null, null)
        }
    }
}
