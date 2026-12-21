package io.github.leonardroepcke.fallow.android

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import io.github.leonardroepcke.fallow.FallowApplication
import io.github.leonardroepcke.fallow.R
import io.github.leonardroepcke.fallow.core.ChangeResult

class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val hub = (application as FallowApplication).hub
        val profile = hub.config.value.focusProfiles.firstOrNull()
        val result = profile?.let(hub::startFocus)
        val message = when (result) {
            null -> getString(R.string.no_profile)
            is ChangeResult.Refused -> result.reason
            else -> getString(R.string.focus_started, profile.name)
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }
}
