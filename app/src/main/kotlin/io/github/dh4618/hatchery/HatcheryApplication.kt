package io.github.dh4618.hatchery

import android.app.Application
import android.content.Intent
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.model.Demo
import io.github.dh4618.hatchery.model.LocalStore
import io.github.dh4618.hatchery.sync.Accounts
import java.io.File

/** Holds the app model for as long as the app runs, so it outlives any one screen. */
class HatcheryApplication : Application() {
    private var model: AppModel? = null

    /** The model, made on first use from how the app was launched: the demo, from a debug
     *  build's launch extras, lives in memory and never signs in to anyone's account. */
    fun model(intent: Intent?): AppModel = model ?: run {
        val demo = Demo.isOn(intent)
        val local = LocalStore(if (demo) null else File(filesDir, "records.json"))
        val accounts = if (demo) null else Accounts.start(this)
        AppModel(this, local, accounts).also { made ->
            if (demo && intent != null) Demo.prepare(made, Demo.options(intent))
            model = made
        }
    }
}
