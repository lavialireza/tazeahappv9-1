package com.example.bookapp.data

import androidx.test.core.app.ApplicationProvider
import com.example.bookapp.BuildConfig
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ViewerAccessPolicySecurityTest {
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun permissionHierarchyQaHasNoFailures() {
        val result = PermissionQa.run(context)
        assertEquals(result.failures.joinToString("\n"), 0, result.failed)
    }

    @Test
    fun publicViewerCannotWriteProtectedContentEvenWhenStoredPolicyGrantsIt() {
        if (!BuildConfig.PUBLIC_VIEWER) return

        ViewerAccessPolicy.setPublicPermissions(
            context,
            ViewerAccessPolicy.permissionLabels.keys.associateWith { true }
        )
        val effective = ViewerAccessPolicy.getEffectivePermissions(context)

        listOf(
            "gallery.add", "gallery.edit", "gallery.delete",
            "footnotes.add", "footnotes.edit", "footnotes.delete",
            "footnoteSync.dictionary",
            "dictionary.add", "dictionary.edit", "dictionary.delete",
            "taziehCorrections.add", "taziehCorrections.edit",
            "taziehCorrections.delete", "taziehCorrections.apply",
            "director.official.publish", "director.copy", "director.export"
        ).forEach { key ->
            assertFalse("$key must remain blocked in the public Viewer", effective[key] == true)
        }
    }

    @Test
    fun disabledAndExpiredSpecialViewerPoliciesFailClosed() {
        val allGranted = ViewerAccessPolicy.permissionLabels.keys.associateWith { true }
        ViewerAccessPolicy.setImportedSpecialPermissions(
            context, allGranted, expiresAt = null, version = 1,
            profile = ViewerAccessPolicy.PROFILE_CUSTOM, enabled = false
        )
        assertTrue(ViewerAccessPolicy.getEffectivePermissions(context).isEmpty())

        ViewerAccessPolicy.setImportedSpecialPermissions(
            context, allGranted, expiresAt = System.currentTimeMillis() - 1_000L, version = 2,
            profile = ViewerAccessPolicy.PROFILE_CUSTOM, enabled = true
        )
        assertTrue(ViewerAccessPolicy.getEffectivePermissions(context).isEmpty())
    }
}
