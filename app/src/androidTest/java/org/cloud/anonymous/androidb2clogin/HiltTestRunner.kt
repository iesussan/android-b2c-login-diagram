package org.cloud.anonymous.androidb2clogin

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import dagger.hilt.android.testing.HiltTestApplication

/**
 * Custom test runner for Hilt instrumented tests.
 * 
 * Following android-testing skill:
 * - Uses HiltTestApplication as the application class
 * - Required for @HiltAndroidTest annotations to work
 * 
 * Configure in build.gradle.kts:
 * testInstrumentationRunner = "org.cloud.anonymous.androidb2clogin.HiltTestRunner"
 */
class HiltTestRunner : AndroidJUnitRunner() {
    
    override fun newApplication(
        classLoader: ClassLoader?,
        className: String?,
        context: Context?
    ): Application {
        return super.newApplication(classLoader, HiltTestApplication::class.java.name, context)
    }
}
