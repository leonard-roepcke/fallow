package io.github.leonardroepcke.fallow.android

import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.RuntimeState
import io.github.leonardroepcke.fallow.core.Session
import io.github.leonardroepcke.fallow.core.decodeConfig
import io.github.leonardroepcke.fallow.core.decodeRuntime
import io.github.leonardroepcke.fallow.core.encodeConfig
import io.github.leonardroepcke.fallow.core.encodeRuntime
import java.io.File

class SessionStore(folder: File) {
    private val configFile = TextFile(folder, "config.json")
    private val runtimeFile = TextFile(folder, "runtime.json")
    private var written: Session? = null

    fun read(): Session = Session(
        config = configFile.read(::decodeConfig) ?: Config(),
        runtime = runtimeFile.read(::decodeRuntime) ?: RuntimeState(),
    ).also { written = it }

    fun write(session: Session) {
        if (session.config != written?.config) configFile.write(encodeConfig(session.config))
        if (session.runtime != written?.runtime) runtimeFile.write(encodeRuntime(session.runtime))
        written = session
    }
}
