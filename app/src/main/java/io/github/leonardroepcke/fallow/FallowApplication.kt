package io.github.leonardroepcke.fallow

import android.app.Application
import io.github.leonardroepcke.fallow.core.Hub

class FallowApplication : Application() {
    val hub: Hub by lazy { TODO() }
}
