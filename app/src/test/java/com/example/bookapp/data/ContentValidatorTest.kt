package com.example.bookapp.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ContentValidator uses Android's org.json implementation. Run these tests
 * with Robolectric so JSONObject/JSONArray execute real parsing behavior
 * instead of android.jar's default-value stubs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class ContentValidatorTest {

    @Test
    fun `valid content with stable uids passes`() {
        val json = """[{"uid":"f1","title":"اصفهان","taziehs":[{"uid":"t1","title":"عاشورا","roles":[{"uid":"r1","title":"امام","sections":[{"uid":"s1","title":"ورود","content":"متن"}]}]}]}]"""

        assertTrue(ContentValidator.validate(json).isEmpty())
    }

    @Test
    fun `duplicate section uid is rejected`() {
        val json = """[{"uid":"f1","title":"اصفهان","taziehs":[{"uid":"t1","title":"عاشورا","roles":[{"uid":"r1","title":"امام","sections":[{"uid":"s1","title":"A","content":"متن"},{"uid":"s1","title":"B","content":"متن"}]}]}]}]"""

        val errors = ContentValidator.validate(json)

        assertFalse("فهرست خطاها خالی است: $errors", errors.isEmpty())
        assertTrue(
            "خطای UID تکراری گزارش نشده است. خطاهای واقعی: ${errors.joinToString(" | ")}",
            errors.any {
                it.contains("uid", ignoreCase = true) &&
                    it.contains("s1")
            }
        )
    }

    @Test
    fun `duplicate section uid across roles is rejected`() {
        val json = """[{"uid":"f1","title":"اصفهان","taziehs":[{"uid":"t1","title":"عاشورا","roles":[{"uid":"r1","title":"امام","sections":[{"uid":"s1","title":"بخش اول","content":"متن"}]},{"uid":"r2","title":"حر","sections":[{"uid":"s1","title":"بخش دوم","content":"متن"}]}]}]}]"""

        val errors = ContentValidator.validate(json)

        assertTrue(
            "UID تکراری بخش‌ها در نقش‌های مختلف شناسایی نشد: ${errors.joinToString(" | ")}",
            errors.any {
                it.contains("uid", ignoreCase = true) &&
                    it.contains("s1")
            }
        )
    }
}
