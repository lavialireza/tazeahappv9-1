package com.example.bookapp.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentValidatorTest {

    @Test
    fun `valid content with stable uids passes`() {
        val json = """[{"uid":"f1","title":"اصفهان","taziehs":[{"uid":"t1","title":"عاشورا","roles":[{"uid":"r1","title":"امام","sections":[{"uid":"s1","title":"ورود","content":"متن"}]}]}]}]"""
        assertTrue(ContentValidator.validate(json).isEmpty())
    }

    @Test
fun `duplicate section uid is rejected`() {
    val json = """[{"uid":"f1","title":"اصفهان","taziehs":[{"uid":"t1","title":"عاشورا","roles":[{"uid":"r1","title":"امام","sections":[{"uid":"s1","title":"A","content":"متن"},{"uid":"s1","title":"B","content":"متن"}]}]}]}]"""

    val fields = org.json.JSONArray(json)
    val taziehs = fields.getJSONObject(0).getJSONArray("taziehs")
    val roles = taziehs.getJSONObject(0).getJSONArray("roles")
    val sections = roles.getJSONObject(0).getJSONArray("sections")

    println("DEBUG_FIELDS_COUNT = ${fields.length()}")
    println("DEBUG_SECTIONS_COUNT = ${sections.length()}")
    println("DEBUG_SECTION_UID_1 = ${sections.getJSONObject(0).getString("uid")}")
    println("DEBUG_SECTION_UID_2 = ${sections.getJSONObject(1).getString("uid")}")

    val errors = ContentValidator.validate(json)
    println("DEBUG_VALIDATOR_ERRORS = $errors")

    assertTrue("آرایه باید دو بخش داشته باشد", sections.length() == 2)
    assertTrue(
        "دو UID باید یکسان باشند",
        sections.getJSONObject(0).getString("uid") ==
            sections.getJSONObject(1).getString("uid")
    )
    assertTrue(
        "اعتبارسنجی باید UID تکراری را تشخیص دهد: $errors",
        errors.any { it.contains("تکراری") }
    )
}
