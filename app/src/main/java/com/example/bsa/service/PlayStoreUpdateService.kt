package com.example.bsa.service

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Google Play Store update and Privacy Policy URI helper.
 * Directs users strictly to the official Google Play Store listing and the verified
 * YourView privacy policy without any APK downloading or restricted permissions.
 */
object PlayStoreUpdateService {

    const val PRIVACY_POLICY_URL = "https://yourview.in/privacy"

    fun buildPlayStoreMarketUri(packageName: String): Uri =
        Uri.parse("market://details?id=$packageName")

    fun buildPlayStoreWebUri(packageName: String): Uri =
        Uri.parse("https://play.google.com/store/apps/details?id=$packageName")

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

    fun openPrivacyPolicy(context: Context): Result<Unit> = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
