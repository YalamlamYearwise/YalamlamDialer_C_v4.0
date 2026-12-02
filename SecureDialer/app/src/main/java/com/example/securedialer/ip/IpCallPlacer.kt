package com.example.securedialer.ip

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * What to do for one IP call tap.
 * [intents] are tried in order until one starts (see [IpCallLauncher]).
 */
data class IpCallPlan(
    val intents: List<Intent>,
    val copyNumber: Boolean,
    val toast: String? = null,
)

/** Builds the per-app routing plan. Pure intent building: no network, no contacts or call-log access. */
class IpCallPlacer(context: Context) {

    private val appContext = context.applicationContext
    private val pm = appContext.packageManager
    private val repository = IpAppRepository(appContext)

    fun plan(app: IpApp, number: IpNumberFormatter.Formatted): IpCallPlan {
        // Defense in depth: only digits and an optional leading '+' may ever reach a URI below.
        if (!SAFE_NUMBER.matches(number.value)) return IpCallPlan(emptyList(), copyNumber = false)

        // Not installed -> Play Store page (market:// first, https:// as a fallback).
        if (!repository.isInstalled(app)) return IpCallPlan(storeIntents(app), copyNumber = false)

        val launch = pm.getLaunchIntentForPackage(app.packageName)
        return when (app) {
            // Number is embedded in the link, so nothing is copied. WhatsApp itself shows its
            // "not on WhatsApp" message for unregistered numbers.
            IpApp.WHATSAPP -> IpCallPlan(
                intents = listOfNotNull(whatsApp(app, number), launch),
                copyNumber = false,
            )

            // Clipboard fallback + pre-filled dialer; if the app has no handler, just open it.
            IpApp.ALAAP, IpApp.BRILLIANT, IpApp.ORBITALK -> IpCallPlan(
                intents = listOfNotNull(dial(app, number), launch),
                copyNumber = true,
            )

            IpApp.IMO -> IpCallPlan(
                intents = listOfNotNull(launch),
                copyNumber = true,
                toast = "Number copied! Paste in Imo to call",
            )
        }
    }

    // number.digits is 0-9 only, so the URL cannot be altered by the input.
    private fun whatsApp(app: IpApp, number: IpNumberFormatter.Formatted) =
        Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=${number.digits}"))
            .setPackage(app.packageName)

    // number.value is validated to [+]digits only, so a plain "tel:" URI is safe and keeps the '+' literal.
    private fun dial(app: IpApp, number: IpNumberFormatter.Formatted) =
        Intent(Intent.ACTION_DIAL, Uri.parse("tel:${number.value}"))
            .setPackage(app.packageName)

    private fun storeIntents(app: IpApp): List<Intent> = listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${app.packageName}"))
            .setPackage(PLAY_STORE),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${app.packageName}"))
            .addCategory(Intent.CATEGORY_BROWSABLE),
    )

    private companion object {
        const val PLAY_STORE = "com.android.vending"
        val SAFE_NUMBER = Regex("^\\+?[0-9]{1,15}$")
    }
}

object IpCallLauncher {

    /** Tries each intent in order. Returns false (never throws) if none could be started. */
    fun launchFirst(context: Context, intents: List<Intent>): Boolean {
        for (intent in intents) {
            try {
                context.startActivity(intent)
                return true
            } catch (e: ActivityNotFoundException) {
                // try the next fallback
            } catch (e: SecurityException) {
                // try the next fallback
            }
        }
        return false
    }
}
