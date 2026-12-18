package com.example.bookapp.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.bookapp.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ViewerProtectedWriteBoundaryTest {
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun protectedStoresRejectViewerWritesButRemainAvailableToAdmin() {
        val glossaryPrefs = context.getSharedPreferences("tazieh_glossary", Context.MODE_PRIVATE)
        val correctionPrefs = context.getSharedPreferences("tazieh_corrections", Context.MODE_PRIVATE)
        glossaryPrefs.edit().clear().commit()
        correctionPrefs.edit().clear().commit()

        try {
            if (BuildConfig.PUBLIC_VIEWER) {
                assertBlocked { GlossaryStore.add(context, "واژه آزمایشی", "معنی آزمایشی") }
                assertBlocked { TaziehCorrectionStore.add(context, "صورت نادرست", "صورت درست", "") }

                correctionPrefs.edit().putString(
                    "items",
                    """[{"id":123,"original":"صورت قدیم","corrected":"صورت جدید","explanation":""}]"""
                ).commit()
                val original = TaziehCorrectionStore.get(context).single()

                assertBlocked {
                    TaziehCorrectionStore.update(context, original, "صورت ویرایش‌شده", "صورت صحیح", "")
                }
                assertBlocked { TaziehCorrectionStore.delete(context, original.id) }

                assertTrue(GlossaryStore.get(context).isEmpty())
                assertEquals(listOf(original), TaziehCorrectionStore.get(context))
            } else {
                assertTrue(GlossaryStore.add(context, "واژه آزمایشی", "معنی آزمایشی"))
                assertTrue(TaziehCorrectionStore.add(context, "صورت نادرست", "صورت درست", ""))
                val original = TaziehCorrectionStore.get(context).single()
                assertTrue(TaziehCorrectionStore.update(context, original, "صورت ویرایش‌شده", "صورت صحیح", ""))
                val updated = TaziehCorrectionStore.get(context).single()
                assertEquals("صورت ویرایش‌شده", updated.original)
                assertTrue(TaziehCorrectionStore.delete(context, updated.id))
                assertTrue(TaziehCorrectionStore.get(context).isEmpty())
            }
        } finally {
            glossaryPrefs.edit().clear().commit()
            correctionPrefs.edit().clear().commit()
        }
    }

    @Test
    fun sharedUiAndBackupPathsKeepProtectedWritesBehindViewerGuard() {
        val navigation = File("src/main/java/com/example/bookapp/ui/AppNavigation.kt").readText()
        val libraryNavigation = File("src/main/java/com/example/bookapp/ui/LibraryNavigationRoutes.kt").readText()
        val guardCalls = Regex("ViewerContentWriteGuard\\.check\\(\\)")
            .findAll(navigation + "\\n" + libraryNavigation).count()
        assertTrue("تمام مسیرهای تغییر گالری و پاورقی باید guard داشته باشند.", guardCalls >= 9)

        val backup = File("src/main/java/com/example/bookapp/data/BackupHelper.kt").readText()
        val restoreCall = backup.indexOf("restoreFootnotes(db, root.optJSONArray(\"footnotes\")")
        val viewerGate = backup.lastIndexOf("if (!BuildConfig.PUBLIC_VIEWER)", restoreCall)
        assertTrue("بازیابی پاورقی از نسخه پشتیبان باید فقط در Admin فعال باشد.", restoreCall >= 0 && viewerGate >= 0)
    }

    private fun assertBlocked(action: () -> Unit) {
        val error = runCatching(action).exceptionOrNull()
        assertTrue("Viewer باید عملیات نوشتن محتوای اصلی را رد کند.", error is IllegalStateException)
    }
}
