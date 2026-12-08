package com.madhumangal.util

import com.madhumangal.BuildConfig

object AppConstants {
    val APP_VERSION: String get() = BuildConfig.VERSION_NAME
    val VERSION_CODE: Int get() = BuildConfig.VERSION_CODE
    val DISTRIBUTION_FLAVOR: String get() = BuildConfig.DISTRIBUTION_FLAVOR
    val BUILD_CREATED_AT: String get() = BuildConfig.BUILD_CREATED_AT
    val PRE_ENABLE_ALL_PLUGINS: Boolean get() = BuildConfig.PRE_ENABLE_ALL_PLUGINS
    val IS_DEV_FLAVOR: Boolean get() = BuildConfig.IS_DEV_FLAVOR
}
