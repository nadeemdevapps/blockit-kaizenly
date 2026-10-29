package com.kaizenly.app.engine

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.net.Uri
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import com.kaizenly.app.core.Prefs

/**
 * Essential whitelist, ported 1:1 from blockit's `m8.c`.
 *
 * These are the packages that must keep working even during a session: the own app, the
 * default messaging/dialer/camera/alarm apps, every keyboard, the in-call UI and the
 * dialer/contacts surface. Everything else is a block candidate.
 *
 * Note: launcher / Settings / SystemUI are deliberately absent — blockit handles those with
 * separate guards inside the accessibility service.
 */
class EssentialWhitelist(context: Context) {

    private val app = context.applicationContext
    val packages: MutableSet<String> = LinkedHashSet<String>()

    init {
        val pm = app.packageManager

        // own package
        packages.add(app.packageName)

        // default SMS app: MAIN + CATEGORY_APP_MESSAGING
        addResolved(
            pm,
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)
        )

        // default dialer
        try {
            val telecom = app.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            add(telecom?.defaultDialerPackage)
        } catch (_: Throwable) {
        }

        // default camera
        addResolved(pm, Intent(MediaStore.ACTION_IMAGE_CAPTURE))

        // default IME (from secure setting, before the "/")
        try {
            val ime = Settings.Secure.getString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            if (ime != null) {
                val slash = ime.indexOf('/')
                add(if (slash > 0) ime.substring(0, slash) else ime)
            }
        } catch (_: Throwable) {
        }

        // every enabled IME
        try {
            val imm = app.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.forEach { add(it.packageName) }
        } catch (_: Throwable) {
        }

        // default alarm app
        addResolved(pm, Intent(ACTION_SHOW_ALARMS))

        // in-call surfaces that are not always resolvable
        packages.add("com.android.incallui")
        packages.add("com.samsung.android.incallui")
        packages.add("com.android.phone")

        // dial / contacts surfaces: every activity plus the default one
        val contactIntents = arrayOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:123")),
            Intent(Intent.ACTION_VIEW, Uri.parse("tel:123")),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS)
        )
        for (intent in contactIntents) {
            try {
                pm.queryIntentActivities(intent, 0).forEach { ri ->
                    add(ri.activityInfo?.packageName)
                }
            } catch (_: Throwable) {
            }
            addResolved(pm, intent)
        }

        packages.addAll(
            listOf(
                "com.android.server.telecom",
                "com.android.dialer",
                "com.google.android.dialer",
                "com.android.contacts",
                "com.miui.contacts",
                "com.samsung.android.dialer",
                "com.samsung.android.contacts",
                "com.oneplus.dialer",
                "com.coloros.contacts",
                "com.oppo.contacts",
                "com.vivo.contacts",
                "com.hihonor.contacts",
                "com.huawei.contacts"
            )
        )
    }

    private fun add(pkg: String?) {
        if (!pkg.isNullOrBlank()) packages.add(pkg)
    }

    private fun addResolved(pm: PackageManager, intent: Intent) {
        try {
            val resolved = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            add(resolved?.activityInfo?.packageName)
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val ACTION_SHOW_ALARMS = "android.intent.action.SHOW_ALARMS"
    }
}

/**
 * The allow predicate used during a session. Ported from blockit `b7.a.b(String)`:
 *
 *   essential set  ∪  first (bag_six_owned ? 6 : 3) bag slots  ∪  assistant aliasing
 */
object AllowedPackages {

    private const val BARD = "com.google.android.apps.bard"
    private const val LENS = "com.google.ar.lens"
    private const val GOOGLE_SEARCH = "com.google.android.googlequicksearchbox"

    @Volatile
    private var essential: EssentialWhitelist? = null

    /** Rebuilds the essential list; blockit does this at every session start (`j9.a.u()`). */
    fun refresh(context: Context) {
        essential = try {
            EssentialWhitelist(context)
        } catch (_: Throwable) {
            essential
        }
    }

    fun isEssential(context: Context, pkg: String): Boolean {
        val set = essential ?: EssentialWhitelist(context).also { essential = it }
        return set.packages.contains(pkg)
    }

    fun isBagApp(prefs: Prefs, pkg: String): Boolean =
        prefs.allowedBagPackages().contains(pkg)

    /**
     * blockit lets Gemini/Lens through when one of their aliases sits in the bag, so adding
     * "Google" to the bag does not silently break the assistant/lens flow.
     */
    fun isAssistantAlias(context: Context, prefs: Prefs, pkg: String): Boolean {
        val bag = prefs.allowedBagPackages()
        if (bag.isEmpty()) return false

        val assistant = systemAssistantPackage(context)
        val geminiGroup = listOfNotNull(BARD, assistant)
        if (geminiGroup.contains(pkg) && geminiGroup.any { bag.contains(it) }) return true

        val lensGroup = listOf(LENS, GOOGLE_SEARCH)
        return lensGroup.contains(pkg) && lensGroup.any { bag.contains(it) }
    }

    fun isAllowed(context: Context, prefs: Prefs, pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return true
        if (isEssential(context, pkg)) return true
        if (isBagApp(prefs, pkg)) return true
        return isAssistantAlias(context, prefs, pkg)
    }

    /** `Settings.Secure "assistant"`, falling back to `"voice_interaction_service"`. */
    fun systemAssistantPackage(context: Context): String? {
        fun read(key: String): String? = try {
            Settings.Secure.getString(context.contentResolver, key)
        } catch (_: Throwable) {
            null
        }

        val raw = read("assistant")?.takeIf { it.isNotEmpty() }
            ?: read("voice_interaction_service")?.takeIf { it.isNotEmpty() }
            ?: return null
        val slash = raw.indexOf('/')
        return (if (slash > 0) raw.substring(0, slash) else raw).takeIf { it.isNotEmpty() }
    }
}
