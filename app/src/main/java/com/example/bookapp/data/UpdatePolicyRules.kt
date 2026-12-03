package com.example.bookapp.data

/** Pure rules for interpreting the signed update manifest. */
internal data class UpdatePolicyDecision(
    val updateAvailable: Boolean,
    val mandatory: Boolean
)

internal object UpdatePolicyRules {
    fun evaluate(
        currentVersionCode: Int,
        updateVersionCode: Int,
        minSupportedVersion: Int,
        forceUpdate: Boolean
    ): UpdatePolicyDecision {
        require(currentVersionCode >= 0) { "نسخه نصب‌شده نامعتبر است." }
        require(updateVersionCode > 0) { "نسخه بروزرسانی نامعتبر است." }
        require(minSupportedVersion >= 0 && minSupportedVersion <= updateVersionCode) {
            "حداقل نسخه پشتیبانی‌شده باید بین صفر و نسخه بروزرسانی باشد."
        }

        if (updateVersionCode <= currentVersionCode) {
            require(currentVersionCode >= minSupportedVersion) {
                "نسخه نصب‌شده دیگر پشتیبانی نمی‌شود (حداقل نسخه مجاز: $minSupportedVersion)، اما سرور نسخه جدیدتری ارائه نکرده است."
            }
            return UpdatePolicyDecision(updateAvailable = false, mandatory = false)
        }

        return UpdatePolicyDecision(
            updateAvailable = true,
            mandatory = forceUpdate || currentVersionCode < minSupportedVersion
        )
    }
}
