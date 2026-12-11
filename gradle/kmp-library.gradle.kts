/**
 * KMP migration convention script.
 *
 * Apply this to any Group A module that has been converted from com.android.library
 * to kotlin.multiplatform. It sets the shared Android config (compileSdk, minSdk,
 * Java toolchain) in one place so each module's build.gradle.kts stays minimal.
 *
 * HOW TO REVERT TO ANDROID-ONLY:
 *   1. Remove `apply(from = ...)` from the module's build.gradle.kts.
 *   2. Change the plugins back to `id("com.android.library")`.
 *   3. Move src/commonMain/kotlin back to src/main/kotlin.
 *   Done — Android build works again, this file is never referenced.
 */

// ── Shared Android target config ──────────────────────────────────────────────
// Consumed by the kotlin { android { } } block inside each converted module.
// Modules can override individual values after applying this script.

extra["kmpCompileSdk"] = 36
extra["kmpMinSdk"] = 26
extra["kmpJvmTarget"] = 21
