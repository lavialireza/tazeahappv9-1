package com.example.bookapp.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Validates imported content and checks UID uniqueness
 * independently for each entity type.
 */
object ContentValidator {

    fun validate(text: String): List<String> {
        val errors = mutableListOf<String>()

        val root = try {
            text.trim().let { value ->
                when {
                    value.startsWith("[") -> JSONArray(value)
                    value.startsWith("{") -> {
                        JSONObject(value).optJSONArray("fields")
                            ?: return listOf(
                                "ریشه فایل باید آرایه JSON یا شیء دارای fields باشد"
                            )
                    }
                    else -> return listOf(
                        "ریشه فایل باید آرایه JSON یا شیء دارای fields باشد"
                    )
                }
            }
        } catch (_: Exception) {
            return listOf("ساختار JSON معتبر نیست")
        }

        val fieldUids = mutableSetOf<String>()
        val taziehUids = mutableSetOf<String>()
        val roleUids = mutableSetOf<String>()

        for (fi in 0 until root.length()) {
            val field = root.optJSONObject(fi)
            if (field == null) {
                errors.add("Field شماره $fi معتبر نیست")
                continue
            }

            registerUid(field, "Field", fieldUids, errors)

            if (field.optString("title").isBlank()) {
                errors.add("Field شماره $fi عنوان ندارد")
            }

            val taziehs = field.optJSONArray("taziehs")
            if (taziehs == null) {
                errors.add("Field شماره $fi آرایه taziehs ندارد")
                continue
            }

            for (ti in 0 until taziehs.length()) {
                val tazieh = taziehs.optJSONObject(ti)
                if (tazieh == null) {
                    errors.add("Tazieh $fi/$ti معتبر نیست")
                    continue
                }

                registerUid(tazieh, "Tazieh", taziehUids, errors)

                val roles = tazieh.optJSONArray("roles")
                if (roles == null) {
                    errors.add("Tazieh $fi/$ti آرایه roles ندارد")
                    continue
                }

                for (ri in 0 until roles.length()) {
                    val role = roles.optJSONObject(ri)
                    if (role == null) {
                        errors.add("Role $fi/$ti/$ri معتبر نیست")
                        continue
                    }

                    registerUid(role, "Role", roleUids, errors)

                    val sections = role.optJSONArray("sections")
                    if (sections == null) {
                        errors.add("Role $fi/$ti/$ri آرایه sections ندارد")
                        continue
                    }

                    for (si in 0 until sections.length()) {
                        val section = sections.optJSONObject(si)
                        if (section == null) {
                            errors.add("Section $fi/$ti/$ri/$si معتبر نیست")
                            continue
                        }

                        if (!section.has("content")) {
                            errors.add(
                                "Section ${section.optString("uid", "")} فیلد content ندارد"
                            )
                        }
                    }
                }
            }
        }

        // Run section UID validation as a separate recursive pass. This keeps
        // section identity checks independent from the structural validation
        // loops above and catches duplicates across every role and tazieh.
        validateSectionUidDuplicates(root, errors)

        return errors
    }

    private fun validateSectionUidDuplicates(
        root: JSONArray,
        errors: MutableList<String>
    ) {
        val seenSectionUids = mutableSetOf<String>()

        fun scan(value: Any?) {
            when (value) {
                is JSONObject -> {
                    val keys = value.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val child = value.opt(key)

                        if (key == "sections" && child is JSONArray) {
                            for (index in 0 until child.length()) {
                                val section = child.optJSONObject(index) ?: continue
                                val uid = section.opt("uid")?.toString()?.trim().orEmpty()
                                if (uid.isBlank()) continue

                                if (!seenSectionUids.add(uid)) {
                                    errors.add(
                                        "Section دارای uid تکراری است: $uid"
                                    )
                                }
                            }
                        }

                        scan(child)
                    }
                }

                is JSONArray -> {
                    for (index in 0 until value.length()) {
                        scan(value.opt(index))
                    }
                }
            }
        }

        scan(root)
    }

    private fun registerUid(
        obj: JSONObject,
        kind: String,
        seen: MutableSet<String>,
        errors: MutableList<String>
    ) {
        val uid = obj.opt("uid")?.toString()?.trim().orEmpty()
        if (uid.isBlank()) return

        if (!seen.add(uid)) {
            errors.add("$kind دارای uid تکراری است: $uid")
        }
    }
}
