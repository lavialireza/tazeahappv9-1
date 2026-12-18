package com.example.bookapp.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent

/**
 * عملیات کپی، اشتراک‌گذاری و گزارش اشکال محتوای متن در صفحه مطالعه.
 * پیاده‌سازی‌ها بدون تغییر رفتاری از TextScreen.kt جدا شده‌اند.
 */
internal fun copyToClipboard(context: Context, title: String, content: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(title, content)
    clipboard.setPrimaryClip(clip)
}

internal fun shareText(context: Context, title: String, content: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, "$title\n\n$content")
    }
    context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری"))
}

internal fun shareSectionLink(context: Context, title: String, sectionId: Long) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, "«$title» را در اپلیکیشن تعزیه ببینید:\ntaziehapp://section/$sectionId")
    }
    context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری لینک"))
}

/**
 * یک ایمیل با متن بخش و شناسه‌اش آماده می‌کند تا کاربر بتواند غلط تایپی یا
 * اشکال احتمالی حاصل از تبدیل Word→JSON را به سازنده‌ی برنامه گزارش دهد.
 * جای‌گذارنده‌ی [ایمیل خودتان را اینجا بنویسید] باید با ایمیل واقعی جایگزین شود.
 */
internal fun reportContentIssue(context: Context, title: String, content: String, sectionId: Long?) {
    val body = buildString {
        appendLine("توضیح اشکال (لطفاً اینجا بنویسید):")
        appendLine()
        appendLine("——————————")
        appendLine("عنوان بخش: $title")
        if (sectionId != null) appendLine("شناسه بخش: $sectionId")
        appendLine("متن فعلی:")
        appendLine(content)
    }
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = android.net.Uri.parse("mailto:")
        putExtra(Intent.EXTRA_EMAIL, arrayOf("your-email@example.com"))
        putExtra(Intent.EXTRA_SUBJECT, "گزارش اشکال محتوا: $title")
        putExtra(Intent.EXTRA_TEXT, body)
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        // اگر هیچ اپ ایمیلی نصب نبود، به‌جایش اشتراک‌گذاری عمومی نشان می‌دهیم
        shareText(context, "گزارش اشکال: $title", body)
    }
}
