package io.github.stevelinux.splsense

import android.app.Application

class SplSenseApp : Application() {
    val settings by lazy { Settings(this) }
    val sessions by lazy { SessionStore(this) }
    val meter by lazy { MeterEngine(this, settings, sessions) }
    val plans by lazy { PlanStore(this) }
    val generator by lazy { SoundGenerator(this) }
}
