package com.aeroflow.overlay

/**
 * Reason why the Air Mouse cursor is hidden (or [VISIBLE] when allowed to display).
 */
enum class CursorHideReason {
    VISIBLE,
    DISABLED,
    KEYGUARD_LOCKED,
    IME_VISIBLE,
    EXCLUDED_PACKAGE,
    INACTIVITY_TIMEOUT
}

/**
 * Immutable input snapshot evaluated by [AutoHideAndBlacklistPolicy].
 */
data class CursorPolicyState(
    val cursorEnabled: Boolean = true,
    val autoHideEnabled: Boolean = true,
    val autoHideTimeoutMs: Long = 4000L,
    val lastActivityMs: Long = 0L,
    val nowMs: Long = 0L,
    val isKeyguardLocked: Boolean = false,
    val isImeVisible: Boolean = false,
    val foregroundPackage: String = "",
    val excludedPackages: Set<String> = emptySet()
)

/**
 * Pure Kotlin policy determining whether the Air Mouse cursor should be visible or auto-hidden.
 *
 * Hides the cursor when:
 * 1. Cursor is explicitly disabled
 * 2. Device is on the lock screen (`isKeyguardLocked`)
 * 3. Software keyboard is visible (`isImeVisible`)
 * 4. Foreground app package is in `excludedPackages`
 * 5. Inactivity exceeds `autoHideTimeoutMs` (when `autoHideEnabled` and timeout > 0)
 */
object AutoHideAndBlacklistPolicy {

    fun evaluate(state: CursorPolicyState): CursorHideReason {
        if (!state.cursorEnabled) return CursorHideReason.DISABLED
        if (state.isKeyguardLocked) return CursorHideReason.KEYGUARD_LOCKED
        if (state.isImeVisible) return CursorHideReason.IME_VISIBLE
        if (isPackageExcluded(state.foregroundPackage, state.excludedPackages)) {
            return CursorHideReason.EXCLUDED_PACKAGE
        }
        if (state.autoHideEnabled && state.autoHideTimeoutMs > 0L) {
            val idleMs = (state.nowMs - state.lastActivityMs).coerceAtLeast(0L)
            if (idleMs >= state.autoHideTimeoutMs) {
                return CursorHideReason.INACTIVITY_TIMEOUT
            }
        }
        return CursorHideReason.VISIBLE
    }

    fun shouldShowCursor(state: CursorPolicyState): Boolean {
        return evaluate(state) == CursorHideReason.VISIBLE
    }

    fun isPackageExcluded(packageName: String, excludedPackages: Set<String>): Boolean {
        val pkg = packageName.trim()
        if (pkg.isEmpty() || excludedPackages.isEmpty()) return false
        return excludedPackages.any { it.trim().equals(pkg, ignoreCase = true) }
    }
}
