package com.example.bookapp.data

import com.example.bookapp.BuildConfig
import org.junit.Assert.assertTrue
import org.junit.Test

/** قرارداد Stage78: مسیرهای ذخیره محتوای اصلی باید از guard مرکزی عبور کنند. */
class ViewerContentWriteGuardContractTest {
    @Test
    fun guardObjectExistsAndEnforcesFlavorPolicy() {
        if (BuildConfig.PUBLIC_VIEWER) {
            // Viewer must reject writes to protected/main content.
            val error = runCatching { ViewerContentWriteGuard.check() }.exceptionOrNull()
            assertTrue(
                "ViewerContentWriteGuard باید در Viewer خطای IllegalStateException بدهد.",
                error is IllegalStateException
            )
        } else {
            // Admin is allowed to write protected/main content.
            ViewerContentWriteGuard.check()
        }
    }
}
