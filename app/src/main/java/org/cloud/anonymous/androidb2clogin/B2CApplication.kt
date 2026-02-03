package org.cloud.anonymous.androidb2clogin

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Application class with Hilt dependency injection.
 * 
 * @HiltAndroidApp triggers Hilt's code generation and serves as
 * the application-level dependency container.
 */
@HiltAndroidApp
class B2CApplication : Application()
