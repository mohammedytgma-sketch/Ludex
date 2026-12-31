package com.example

/**
 * Single source of truth for the app version, read dynamically from the generated
 * [BuildConfig] fields so every new APK build automatically knows its exact version.
 */
val CURRENT_APP_VERSION: Int
    get() = BuildConfig.VERSION_CODE

val CURRENT_VERSION_NAME: String
    get() = BuildConfig.VERSION_NAME
