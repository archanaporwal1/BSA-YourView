package com.example.bsa.service

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Google Play Store update, legal links, and official YourView support helper.
 * Directs users strictly to the official Google Play Store listing, YourView legal/help pages,
 * and official support mail (yourview.in@gmail.com) without any APK downloading or restricted permissions.
 */
object PlayStoreUpdateService {

    const val SUPPORT_EMAIL = "yourview.in@gmail.com"
    const val PRIVACY_POLICY_URL = "https://yourview.in/privacy"
    const val TERMS_OF_SERVICE_URL = "https://yourview.in/terms"
    const val HELP_CENTER_URL = "https://yourview.in/help"

    fun buildPlayStoreMarketUri(packageName: String): Uri =
        Uri.parse("market://details?id=$packageName")

    fun buildPlayStoreWebUri(packageName: String): Uri =
        Uri.parse("https://play.google.com/store/apps/details?id=$packageName")

    fun buildSupportMailUri(
        subject: String = "BSA-YourView Support Inquiry",
        body: String = ""
    ): Uri {
        val sb = StringBuilder("mailto:$SUPPORT_EMAIL")
        val params = mutableListOf<String>()
        if (subject.isNotBlank()) params.add("subject=${Uri.encode(subject)}")
        if (body.isNotBlank()) params.add("body=${Uri.encode(body)}")
        if (params.isNotEmpty()) {
            sb.append("?").append(params.joinToString("&"))
        }
        return Uri.parse(sb.toString())
    }

    fun openPlayStoreListing(context: Context): Result<Unit> = runCatching {
        val pkg = context.packageName
        val marketIntent = Intent(Intent.ACTION_VIEW, buildPlayStoreMarketUri(pkg)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(marketIntent)
        } catch (_: Exception) {
            val webIntent = Intent(Intent.ACTION_VIEW, buildPlayStoreWebUri(pkg)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webIntent)
        }
    }

    fun openPrivacyPolicy(context: Context): Result<Unit> = openExternalUrl(context, PRIVACY_POLICY_URL)

    fun openTermsOfService(context: Context): Result<Unit> = openExternalUrl(context, TERMS_OF_SERVICE_URL)

    fun openHelpCenter(context: Context): Result<Unit> = openExternalUrl(context, HELP_CENTER_URL)

    fun openSupportEmail(
        context: Context,
        appVersion: String = ""
    ): Result<Unit> = runCatching {
        val versionLine = if (appVersion.isNotBlank()) "\nApp Version: $appVersion" else ""
        val subject = "BSA-YourView Support Request"
        val body = "Hello YourView Support Team,\n\nPlease describe your question or feedback below:$versionLine\n"
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_EMAIL, arrayOf(SUPPORT_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun openExternalUrl(context: Context, url: String): Result<Unit> = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
