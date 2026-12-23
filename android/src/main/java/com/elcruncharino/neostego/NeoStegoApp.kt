/*
 * Steganography utility to hide messages into cover files
 * Copyright (c) 2026 Nick Haghiri
 */

package com.elcruncharino.neostego

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.openstego.desktop.OpenStego
import com.openstego.desktop.image.ImageCodecRegistry
import java.util.Locale
import com.openstego.desktop.plugin.jpeguniward.UniwardCostAccelerator as CoreUniwardCostAccelerator

/**
 * Application entry point. Registers the Android image codec for the core steganography engine and
 * initializes core label namespaces. Legacy-encrypted files are handled by the core using portable
 * primitives, so no extra security provider is required.
 */
class NeoStegoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Provide the platform image backend to the core (instead of ServiceLoader discovery)
        ImageCodecRegistry.set(BitmapImageCodec())
        // Optional NEON fast path for UNIWARD costs; the pure-Java path runs unchanged if the native
        // library failed to load (unsupported ABI, older device, etc.)
        if (UniwardCostAccelerator.available) {
            CoreUniwardCostAccelerator.set(UniwardCostAccelerator)
        }
        // Core messages are looked up with the JVM default locale, which the in-app language setting does not
        // change by itself. Follow the app's language here so core messages (wrong password, invalid file and
        // so on) are in the same language as the screens. A language change applies after the next launch.
        AppCompatDelegate.getApplicationLocales().get(0)?.let { Locale.setDefault(it) }
        // Ensure core label namespaces / error codes are registered
        OpenStego.init()
    }
}
