package com.example.firmly.core.appcheck

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/**
 * Debug builds (emulator, sideloaded APK) cannot pass Play Integrity. The debug provider prints
 * a debug secret to logcat on first run ("Enter this debug secret into the allow list..."):
 * add it in Firebase console → App Check → Apps → Manage debug tokens.
 */
internal fun appCheckProviderFactory(): AppCheckProviderFactory = DebugAppCheckProviderFactory.getInstance()
