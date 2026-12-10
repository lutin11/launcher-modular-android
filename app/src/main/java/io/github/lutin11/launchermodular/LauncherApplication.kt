package io.github.lutin11.launchermodular

import android.app.Application
import io.github.lutin11.launchermodular.data.AppContainer

/**
 * Process entry point owning the manual dependency container (audit P1-2).
 *
 * The container is created eagerly but every dependency inside it is lazy,
 * so the HOME start pays nothing beyond one small object. No Hilt: a launcher
 * must stay light at cold start and the build chain stays free of KSP.
 */
class LauncherApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
