package com.kaizenly.app.engine

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityWindowInfo
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import java.util.Locale

/**
 * Block engine, ported in behaviour from blockit's `it.mirko.system.BlockAccessibilityService`.
 *
 * Two event streams are used:
 *  - TYPE_WINDOWS_CHANGED: floating windows, notification shade, IME tracking.
 *  - TYPE_WINDOW_STATE_CHANGED: foreground app enforcement.
 *
 * The block screen is not an overlay: when an unapproved app reaches the foreground we bring
 * our own MainActivity to the front (blockit does the same with HomeActivity).
 */
class BlockAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())

    private var lastShadeActionAt = 0L
    private var lastAllowedFocusAt = 0L
    private var lastSurfacePkg: String? = null
    private var lastFloatCheckAt = 0L
    private var lastFloatActionAt = 0L
    private var floatStrikes = 0
    private var lastFloatStrikeAt = 0L
    private var lastPowerMenuAt = 0L
    private var bounceTarget: String? = null

    private var imePackages: Set<String> = emptySet()
    private var imeFetchedAt = 0L

    private var authCache = false
    private var authCacheAt = 0L

    private val systemAppCache = HashMap<String, Boolean>()
    private var launcherPkg: String? = null
    private var launcherResolved = false

    private val recheck = Runnable { recheckTopApp() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        LockManager.init(this)
        // Verified: j9.a.o() revokes a settings pass as soon as the guardian is back.
        LockManager.revokeSettingsPass()
        if (LockManager.isActive()) LockManager.ensureRunning()
        Log.i(TAG, "accessibility engine connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        try {
            when (event.eventType) {
                AccessibilityEvent.TYPE_WINDOWS_CHANGED -> onWindowsChanged()
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> onWindowStateChanged(event)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "event handling failed", t)
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    // ------------------------------------------------------------------ TYPE_WINDOWS_CHANGED

    /** Verified: dismissShadeIfSessionActive + enforceNoFloatingWindows. */
    private fun onWindowsChanged() {
        if (!LockManager.isEnforcing()) return
        val now = SystemClock.uptimeMillis()

        if (!isKeyguardLocked() && !isImeVisible() && !isAuthPromptOnScreen()) {
            if (now - lastShadeActionAt >= 400) {
                lastShadeActionAt = now
                if (Build.VERSION.SDK_INT >= 31) {
                    performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                } else {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
            }
        }

        enforceNoFloatingWindows()
    }

    /**
     * Verified: floating windows (PiP / small freeform / bubbles) are dismissed or punished
     * with block screen + lock screen. A window that only sits above an allowed app is a panel
     * and is left alone.
     */
    private fun enforceNoFloatingWindows() {
        val now = SystemClock.uptimeMillis()
        if (now - lastFloatCheckAt < 1200) return
        lastFloatCheckAt = now
        if (!LockManager.isEnforcing() || isKeyguardLocked()) return
        if (isImeVisible()) return

        val screen = screenSize()
        val screenMin = minOf(screen.first, screen.second).toFloat()
        val screenMax = maxOf(screen.first, screen.second).toFloat()
        if (screenMin <= 0f || screenMax <= 0f) return

        var otherApps = 0
        var hasSmall = false
        var smallBounds: Rect? = null

        val windowList = try {
            windows
        } catch (_: Throwable) {
            emptyList()
        }

        for (window in windowList) {
            if (window == null || window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = try {
                window.root
            } catch (_: Throwable) {
                null
            } ?: continue
            val pkg = root.packageName?.toString() ?: continue

            if (pkg == packageName) {
                if (isSmallWindow(window, screenMin, screenMax)) {
                    hasSmall = true
                    smallBounds = boundsOf(window)
                }
                continue
            }
            if (pkg == "com.android.systemui" || pkg == "android") continue

            otherApps++

            if (LockManager.isAllowedPackage(pkg) || isIme(pkg)) continue
            if (pkg == lastSurfacePkg) continue
            if (isDocsUi(pkg)) continue

            if (!isSmallWindow(window, screenMin, screenMax)) continue

            // Focus is still on an allowed app: this is a panel, not an escape.
            if (focusedAppStillAllowed()) continue
            if (isAuthPromptOnScreen()) continue
            if (now - lastFloatActionAt < 120) continue
            lastFloatActionAt = now

            hasSmall = true
            smallBounds = boundsOf(window)

            if (dismissWindow(root)) {
                Log.i(TAG, "dismissed floating window of $pkg")
            } else {
                Log.i(TAG, "floating window of $pkg -> block screen + lock")
                bounce(pkg)
                performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            }
            return
        }

        // Two strikes of "floating window + another app on screen" within 5 s.
        if (hasSmall && otherApps > 0) {
            floatStrikes++
            if (floatStrikes >= 2 && now - lastFloatStrikeAt > 5000) {
                lastFloatStrikeAt = now
                floatStrikes = 0
                Log.i(TAG, "split/floating escape (${smallBounds?.width()}x${smallBounds?.height()}) -> block + lock")
                bounce(packageName)
                performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            }
        } else {
            floatStrikes = 0
        }
    }

    // ------------------------------------------------------------------ TYPE_WINDOW_STATE_CHANGED

    private fun onWindowStateChanged(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString().orEmpty()
        val lower = cls.lowercase(Locale.ROOT)

        // Verified: power menu is closed during a session.
        if (isPowerMenuClass(lower) || isPowerMenuWindowTitle()) {
            closePowerMenu()
            return
        }

        if (pkg == "com.android.systemui") {
            enforceShadeClosed(lower)
            enforceNoRecents(event, lower)
            return
        }
        if (pkg == "android") return
        if (isIme(pkg)) return
        if (pkg == packageName) return

        if (!LockManager.isEnforcing()) {
            lastSurfacePkg = pkg
            return
        }

        // Keyguard / biometric / app-lock surfaces.
        if (isKeyguardSurface(pkg, lower)) return
        // Document pickers, photo pickers, downloads UI (system apps only).
        if (isDocsUi(pkg)) return
        // Emergency dialer.
        if (isEmergency(pkg, lower)) return
        // Resolver / chooser / dual-app surfaces.
        if (isResolver(pkg, lower)) return
        // Browser custom tabs.
        if (lower.contains("customtab")) return

        // Google sign-in and Play billing sheets are exempt (verified: GMS/GSF/vending branches).
        if (isPurchaseExempt(pkg, lower)) {
            lastSurfacePkg = pkg
            return
        }

        // Allowed app: remember focus and keep going.
        if (LockManager.isAllowedPackage(pkg)) {
            lastAllowedFocusAt = SystemClock.uptimeMillis()
            lastSurfacePkg = pkg
            return
        }

        // Authentication prompt (password / biometric / PIN) is never interrupted.
        if (isAuthPromptOnScreen()) return
        // A system surface shown above an allowed app is not an escape.
        if (systemSurfaceOverAllowedApp(pkg)) return
        // Focused window still an allowed app: panel over an allowed app.
        if (focusedAppStillAllowed()) {
            handler.removeCallbacks(recheck)
            handler.postDelayed(recheck, 900)
            return
        }
        // System surface right after returning from the bag: give it 15 s.
        if (heldBackSystemSurface(pkg)) {
            lastSurfacePkg = pkg
            return
        }
        // Lock screen: leave the system alone.
        if (isKeyguardLocked()) return

        Log.i(TAG, "blocked app -> $pkg / $cls")
        bounce(pkg)
    }

    // ------------------------------------------------------------------ bounce

    /**
     * Verified: `b(a, pkg)`.
     * If overlay permission is gone we press HOME first (so the block screen is not drawn
     * over a dead surface), then open our own block screen and re-check after 700 ms.
     * blockit does not debounce this; every call re-asserts the block screen.
     */
    private fun bounce(pkg: String) {
        lastSurfacePkg = pkg

        if (!isLauncher(pkg) && !Settings.canDrawOverlays(this)) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            Log.w(TAG, "overlay_lost_in_session ($pkg)")
        }

        bounceTarget = pkg
        LockManager.showBlockScreen()
        handler.removeCallbacks(recheck)
        handler.postDelayed(recheck, 700L)
    }

    /**
     * Verified: `i9.c` case 1.
     * If the bounced app is still the top app 700 ms later the Activity start was refused;
     * blockit presses HOME, opens the block screen again and escalates after another 900 ms.
     */
    private fun recheckTopApp() {
        val target = bounceTarget ?: return
        if (!LockManager.isEnforcing()) return
        if (isKeyguardLocked()) return
        val top = topAppPackage() ?: return
        if (top != target) return

        Log.w(TAG, "bounce failed on $target (background activity start denied?) -> HOME")
        performGlobalAction(GLOBAL_ACTION_HOME)
        LockManager.showBlockScreen()

        handler.postDelayed({
            if (!LockManager.isEnforcing() || isKeyguardLocked()) return@postDelayed
            if (topAppPackage() == target) {
                Log.w(TAG, "still inside $target after HOME -> lock screen")
                performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            }
        }, 900L)
    }

    // ------------------------------------------------------------------ systemui guards

    /** Verified: `g(event)` — shade / dialogs closed during a session. */
    private fun enforceShadeClosed(lower: String) {
        if (!LockManager.isEnforcing()) return

        if (isKeyguardLocked()) {
            if (isKeyguardClass(lower)) return
            if (lower.contains("fgsmanager") || lower.contains("taskmanager") ||
                lower.contains("runningapp") || lower.contains("foregroundservice") ||
                lower.contains("dialog")
            ) {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
            return
        }

        if (isImeVisible()) return
        if (isAuthPromptOnScreen()) return

        // A bag app was just opened: do not press BACK over it.
        val now = SystemClock.uptimeMillis()
        if (lastAllowedFocusAt != 0L && now - lastAllowedFocusAt < 4000) return
        if (now - lastShadeActionAt < 400) return

        lastShadeActionAt = now
        if (Build.VERSION.SDK_INT >= 31) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
        Log.d(TAG, "closed systemui surface: $lower")
    }

    /** Verified: `f(event)` — recents / split screen / small window escape. */
    private fun enforceNoRecents(event: AccessibilityEvent, lower: String) {
        if (!LockManager.isEnforcing()) return
        if (isKeyguardLocked()) return
        if (isAuthPromptOnScreen()) return
        if (isImeVisible()) return
        if (lower.contains("emergency")) return

        // The shade / volume / toasts are handled by enforceShadeClosed, not here.
        if (lower.contains("notification") || lower.contains("shade") ||
            lower.contains("statusbar") || lower.contains("quick") ||
            lower.contains("volume") || lower.contains("toast")
        ) return

        val recentsClass = lower.contains("recent") || lower.contains("overview") ||
            lower.contains("taskview") || lower.contains("taskswitcher") ||
            lower.contains("multiwindow") || lower.contains("multitask") ||
            lower.contains("splitscreen") || lower.contains("freeform") ||
            lower.contains("smallwindow")

        val window = windowOf(event)
        val fullscreenSystemUi = window != null &&
            window.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
            !isSmallWindow(window, screenSize().first.toFloat(), screenSize().second.toFloat())

        if (!recentsClass && !fullscreenSystemUi) return
        if (!eventFromActiveWindow(event)) return

        Log.i(TAG, "recents/split escape -> block screen ($lower)")
        bounce("com.android.systemui")
    }

    /** Verified: `e(cls)` — power menu closed with BACK, repeated. */
    private fun closePowerMenu() {
        val now = SystemClock.uptimeMillis()
        if (now - lastPowerMenuAt < 120) return
        lastPowerMenuAt = now
        performGlobalAction(GLOBAL_ACTION_BACK)
        handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_BACK) }, 300)
        handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_BACK) }, 800)
        Log.i(TAG, "power menu closed")
    }

    // ------------------------------------------------------------------ predicates

    /** Verified: `y(str)` — FLAG_SYSTEM or FLAG_UPDATED_SYSTEM_APP. */
    private fun isSystemApp(pkg: String): Boolean {
        systemAppCache[pkg]?.let { return it }
        if (systemAppCache.size > 128) systemAppCache.clear()
        val result = try {
            val info = packageManager.getApplicationInfo(pkg, 0)
            (info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
        } catch (_: Throwable) {
            false
        }
        systemAppCache[pkg] = result
        return result
    }

    /** Verified: `A(str)` — documents / photo pickers / downloads UI. */
    private fun isDocsUi(pkg: String): Boolean {
        val p = pkg.lowercase(Locale.ROOT)
        val listed = p == "com.android.documentsui" || p == "com.google.android.documentsui" ||
            p == "com.google.android.photopicker" || p == "com.android.photopicker" ||
            p == "com.android.providers.media.module" || p == "com.google.android.providers.media.module" ||
            p == "com.android.providers.downloads.ui"
        return listed && isSystemApp(pkg)
    }

    /** Verified: `p(pkg, cls)` — emergency dialer. */
    private fun isEmergency(pkg: String, lower: String): Boolean =
        (lower.contains("emergency") || pkg.lowercase(Locale.ROOT).contains("emergency")) && isSystemApp(pkg)

    /** Verified: `k(pkg, cls)` — resolver / chooser / dual-app. */
    private fun isResolver(pkg: String, lower: String): Boolean {
        val p = pkg.lowercase(Locale.ROOT)
        val surface = lower.contains("resolver") || lower.contains("chooser") ||
            lower.contains("xspace") || lower.contains("dualapp") || lower.contains("dual_app") ||
            p == "com.android.intentresolver" || p.contains("securitycore")
        return surface && isSystemApp(pkg)
    }

    /** Verified: `m(pkg, cls)` — keyguard / biometric / app lock. */
    private fun isKeyguardSurface(pkg: String, lower: String): Boolean {
        val p = pkg.lowercase(Locale.ROOT)
        val keyguard = lower.contains("confirmdevicecredential") || lower.contains("confirmlock") ||
            lower.contains("biometric") || lower.contains("credential") ||
            lower.contains("fingerprint") || lower.contains("iris") ||
            lower.contains("faceunlock") || lower.contains("keyguard")
        val samsung = p.contains("knox") || p.contains("samsung.android.bio") ||
            p.contains("samsung.android.security") || p.contains("samsung.android.lool") ||
            (p.contains("samsung") && (lower.contains("lock") || lower.contains("auth") ||
                lower.contains("verify") || lower.contains("secur")))
        val appLock = lower.contains("applock") || lower.contains("applocker") ||
            lower.contains("applicationlock") || lower.contains("accesscontrol") ||
            p.contains("applock") || p.contains("applocker")
        return (keyguard || samsung || appLock) && isSystemApp(pkg)
    }

    private fun isKeyguardClass(lower: String): Boolean =
        lower.contains("keyguard") || lower.contains("bouncer") || lower.contains("lockscreen") ||
            lower.contains("pin") || lower.contains("pattern") || lower.contains("password") ||
            lower.contains("biometric") || lower.contains("fingerprint") ||
            lower.contains("face") || lower.contains("unlock") || lower.contains("credential") ||
            lower.contains("puk") || lower.contains("knox") || lower.contains("secscreen")

    /** Verified: `l(z)` — authentication prompt on screen. */
    private fun isAuthPromptOnScreen(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - authCacheAt < 300) return authCache
        authCacheAt = now
        authCache = try {
            var found = false
            for (window in windows) {
                if (window == null) continue
                if (!window.isFocused && !window.isActive) continue
                val root = window.root ?: continue
                if (walkForAuthPrompt(root, 0)) {
                    found = true
                    break
                }
            }
            found
        } catch (_: Throwable) {
            false
        }
        return authCache
    }

    private fun walkForAuthPrompt(node: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (node == null || depth > 5) return false
        try {
            val id = node.viewIdResourceName?.lowercase(Locale.ROOT)
            if (id != null && AUTH_VIEW_IDS.any { id.contains(it) }) return true
            val count = minOf(node.childCount, 8)
            for (i in 0 until count) {
                if (walkForAuthPrompt(node.getChild(i), depth + 1)) return true
            }
        } catch (_: Throwable) {
        }
        return false
    }

    /** Verified: `h(a)` — focused application window still belongs to an allowed app. */
    private fun focusedAppStillAllowed(): Boolean {
        return try {
            for (window in windows) {
                if (window == null || window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                if (!window.isFocused && !window.isActive) continue
                val root = window.root ?: continue
                val pkg = root.packageName?.toString() ?: continue
                if (pkg == packageName) return false
                if (LockManager.isAllowedPackage(pkg)) {
                    lastAllowedFocusAt = SystemClock.uptimeMillis()
                    return true
                }
                return pkg == lastSurfacePkg
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    /** Verified: `I(a, str)` — a system surface over an allowed app is not an escape. */
    private fun systemSurfaceOverAllowedApp(pkg: String): Boolean {
        if (!isSystemApp(pkg)) return false
        return try {
            for (window in windows) {
                if (window == null || window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val root = window.root ?: continue
                val other = root.packageName?.toString() ?: continue
                if (other == pkg || other == packageName) continue
                if (LockManager.isAllowedPackage(other)) return true
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Verified: `j(str)` — system surface right after returning from the bag is held back
     * for 15 s so the OS can settle (permission prompts, share sheets, ...).
     */
    private fun heldBackSystemSurface(pkg: String): Boolean {
        val since = lastAllowedFocusAt
        if (since == 0L) return false
        if (SystemClock.uptimeMillis() - since > 15_000) return false
        if (!isSystemApp(pkg)) return false
        return !isSettingsish(pkg)
    }

    /** Verified: `o(str)`. */
    private fun isSettingsish(pkg: String): Boolean {
        val p = pkg.lowercase(Locale.ROOT)
        if (p == settingsPackage()) return true
        if (p == uninstallerPackage()) return true
        if (p.contains("settings") || p.contains("installer")) return true
        if (p == "com.android.vending") return true
        if (p == "com.miui.securitycenter" || p == "com.samsung.android.lool" || p == "com.samsung.android.sm_cn") return true
        return isLauncher(pkg)
    }

    /** Verified: Google sign-in and Play billing sheets. */
    private fun isPurchaseExempt(pkg: String, lower: String): Boolean {
        val p = pkg.lowercase(Locale.ROOT)
        if (p == "com.google.android.gms" || p == "com.google.android.gsf" ||
            p == "com.google.android.gms.policy_sidecar_aps"
        ) {
            val authSurface = lower.contains("signin") || lower.contains("sign_in") ||
                lower.contains(".auth.") || lower.contains("accountchooser") ||
                lower.contains("accountpicker") || lower.contains("addaccount") ||
                lower.contains("consent") || lower.contains("credential") ||
                lower.contains("identity")
            if (authSurface && isSystemApp(pkg)) return true
            val billing = lower.contains("billing") || lower.contains("acquire") ||
                lower.contains("uibuilderhost") || lower.contains("purchase")
            if (billing && isSystemApp(pkg)) {
                purchaseUntil = SystemClock.uptimeMillis() + 240_000
                return true
            }
            return false
        }
        if (p == "com.android.vending") {
            if (SystemClock.uptimeMillis() < purchaseUntil) return true
            val billing = lower.contains("billing") || lower.contains("purchase") ||
                lower.contains("acquire")
            if (billing) {
                purchaseUntil = SystemClock.uptimeMillis() + 240_000
                return true
            }
        }
        return false
    }

    private var purchaseUntil = 0L

    // ------------------------------------------------------------------ helpers

    private fun isIme(pkg: String): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - imeFetchedAt > 60_000 || imePackages.isEmpty()) {
            imeFetchedAt = now
            val set = HashSet<String>()
            try {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.enabledInputMethodList?.forEach { set.add(it.packageName) }
                imm?.inputMethodList?.forEach { set.add(it.packageName) }
                Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.let {
                    val slash = it.indexOf('/')
                    if (slash > 0) set.add(it.substring(0, slash))
                }
            } catch (_: Throwable) {
            }
            set.remove("com.android.systemui")
            set.remove("android")
            set.remove(packageName)
            if (set.isNotEmpty()) imePackages = set
        }
        return imePackages.contains(pkg)
    }

    private fun isImeVisible(): Boolean = try {
        windows.any { it != null && it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
    } catch (_: Throwable) {
        false
    }

    private fun isKeyguardLocked(): Boolean = try {
        (getSystemService(KEYGUARD_SERVICE) as? KeyguardManager)?.isKeyguardLocked == true
    } catch (_: Throwable) {
        false
    }

    /** Verified: `u(str)` + `i(str)`. */
    private fun isLauncher(pkg: String): Boolean {
        if (!launcherResolved) {
            launcherResolved = true
            launcherPkg = try {
                packageManager.resolveActivity(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                    0x00010000 // MATCH_DEFAULT_ONLY
                )?.activityInfo?.packageName
            } catch (_: Throwable) {
                null
            }
        }
        return pkg == launcherPkg
    }

    private fun settingsPackage(): String? = try {
        packageManager.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName
    } catch (_: Throwable) {
        null
    }

    private fun uninstallerPackage(): String? = try {
        packageManager.resolveActivity(
            Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:$packageName")),
            0
        )?.activityInfo?.packageName
    } catch (_: Throwable) {
        null
    }

    private fun isPowerMenuClass(lower: String): Boolean =
        POWER_MENU_CLASSES.any { lower.contains(it) }

    /** Verified: `D()` / `E()` — localized power-menu window titles. */
    private fun isPowerMenuWindowTitle(): Boolean = try {
        val titles = powerMenuTitles
        windows.any { w ->
            if (w == null || w.type == AccessibilityWindowInfo.TYPE_APPLICATION) return@any false
            val title = w.title?.toString()?.trim()?.lowercase(Locale.ROOT) ?: return@any false
            title.isNotEmpty() && (isPowerMenuClass(title) || titles.contains(title))
        }
    } catch (_: Throwable) {
        false
    }

    private val powerMenuTitles: Set<String> by lazy {
        val out = HashSet<String>()
        readSystemString(out, "com.android.systemui", "accessibility_quick_settings_power_menu")
        readSystemString(out, "android", "global_actions")
        readSystemString(out, "android", "power_dialog")
        out
    }

    private fun readSystemString(out: MutableSet<String>, pkg: String, name: String) {
        try {
            val res = if (pkg == "android") {
                android.content.res.Resources.getSystem()
            } else {
                packageManager.getResourcesForApplication(pkg)
            }
            val id = res.getIdentifier(name, "string", pkg)
            if (id != 0) out.add(res.getString(id).trim().lowercase(Locale.ROOT))
        } catch (_: Throwable) {
        }
    }

    private fun windowOf(event: AccessibilityEvent): AccessibilityWindowInfo? = try {
        val id = event.windowId
        if (id == -1) null else windows.firstOrNull { it != null && it.id == id }
    } catch (_: Throwable) {
        null
    }

    private fun eventFromActiveWindow(event: AccessibilityEvent): Boolean = try {
        val id = event.windowId
        if (id == -1) {
            false
        } else {
            windows.any { it != null && it.id == id && (it.isActive || it.isFocused) }
        }
    } catch (_: Throwable) {
        false
    }

    private fun screenSize(): Pair<Int, Int> = try {
        if (Build.VERSION.SDK_INT >= 30) {
            val wm = getSystemService(WINDOW_SERVICE) as android.view.WindowManager
            val bounds = wm.maximumWindowMetrics.bounds
            if (bounds.width() > 0 && bounds.height() > 0) bounds.width() to bounds.height()
            else resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
        } else {
            resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
        }
    } catch (_: Throwable) {
        resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
    }

    private fun boundsOf(window: AccessibilityWindowInfo): Rect =
        Rect().also { try { window.getBoundsInScreen(it) } catch (_: Throwable) { } }

    /** Verified: PiP or smaller than 85 % / 60 % of the screen. */
    private fun isSmallWindow(window: AccessibilityWindowInfo, screenMin: Float, screenMax: Float): Boolean {
        return try {
            if (window.isInPictureInPictureMode) return true
            val r = boundsOf(window)
            if (r.isEmpty) return false
            val wMin = minOf(r.width(), r.height()).toFloat()
            val wMax = maxOf(r.width(), r.height()).toFloat()
            wMin < screenMin * 0.85f || wMax < screenMax * 0.6f
        } catch (_: Throwable) {
            false
        }
    }

    /** Verified: `c(node)` — ACTION_DISMISS on the node or up to 30 descendants. */
    private fun dismissWindow(root: AccessibilityNodeInfo): Boolean {
        return try {
            if (performDismiss(root)) return true
            val queue = java.util.ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            var visited = 0
            while (queue.isNotEmpty() && visited < 30) {
                val node = queue.poll() ?: continue
                visited++
                if (node !== root && performDismiss(node)) return true
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let { queue.add(it) }
                }
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun performDismiss(node: AccessibilityNodeInfo): Boolean = try {
        val has = node.actionList.any { it.id == AccessibilityNodeInfo.AccessibilityAction.ACTION_DISMISS.id }
        has && node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_DISMISS.id)
    } catch (_: Throwable) {
        false
    }

    /** Verified: `J()` — top application package. */
    private fun topAppPackage(): String? {
        return try {
            var bestLayer = Int.MIN_VALUE
            var best: String? = null
            for (window in windows) {
                if (window == null || window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val root = window.root ?: continue
                val pkg = root.packageName?.toString() ?: continue
                if (window.isActive || window.isFocused) {
                    if (pkg != packageName || !isSmallWindow(window, 1f, 1f)) return pkg
                } else if (window.layer > bestLayer) {
                    bestLayer = window.layer
                    best = pkg
                }
            }
            best ?: rootInActiveWindow?.packageName?.toString()
        } catch (_: Throwable) {
            null
        }
    }

    fun isAllowedAppForeground(): Boolean {
        val foreground = topAppPackage() ?: return false
        return foreground != packageName && LockManager.isAllowedPackage(foreground)
    }

    companion object {
        private const val TAG = "KaizenlyEngine"

        @Volatile
        var instance: BlockAccessibilityService? = null
            private set

        private val AUTH_VIEW_IDS = listOf(
            "biometric", "fingerprint", "credential", "auth_", "_auth", "confirm_device",
            "fod_", "udfps", "finger", "fp_", "_fp", "faceunlock", "face_unlock", "iris",
            "lock_pattern", "lockpattern", "password_entry", "passwordentry",
            "pin_entry", "pinentry"
        )

        private val POWER_MENU_CLASSES = listOf(
            "globalaction", "actionsdialog", "powermenu", "power_menu", "poweroff",
            "powerdialog", "shutdown", "rebootdialog"
        )
    }
}
