package io.github.leonardroepcke.fallow.core

data class Session(val config: Config, val runtime: RuntimeState)

data class Outcome(val session: Session, val result: ChangeResult)

fun changeConfig(session: Session, next: Config, today: DayUsage, now: Moment): Outcome = TODO()

fun isLoosening(before: Config, after: Config): Boolean = TODO()

fun startFocus(session: Session, profile: FocusProfile, now: Moment): Outcome = TODO()

fun stopFocus(session: Session, now: Moment): Outcome = TODO()

fun grantBypass(
    session: Session,
    block: Decision.Block,
    minutes: Int,
    useEarnedTime: Boolean,
    now: Moment,
): Outcome = TODO()

fun recordAttempt(session: Session, packageName: String, walkedAway: Boolean, now: Moment): Session = TODO()

fun pauseRules(session: Session, minutes: Int, now: Moment): Outcome = TODO()

fun tick(session: Session, today: DayUsage, foreground: Foreground?, now: Moment): Session = TODO()

fun encodeConfig(config: Config): String = TODO()

fun decodeConfig(text: String): Config? = TODO()

fun encodeRuntime(runtime: RuntimeState): String = TODO()

fun decodeRuntime(text: String): RuntimeState? = TODO()

fun hashPin(pin: String): String = TODO()
