package io.github.leonardroepcke.fallow.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.Bypass
import io.github.leonardroepcke.fallow.core.Cause
import io.github.leonardroepcke.fallow.core.Decision
import io.github.leonardroepcke.fallow.core.describeInstant
import io.github.leonardroepcke.fallow.core.earnedOptions
import io.github.leonardroepcke.fallow.core.formatDuration
import io.github.leonardroepcke.fallow.core.isFirm
import io.github.leonardroepcke.fallow.core.isTyped
import io.github.leonardroepcke.fallow.core.matchesPhrase
import io.github.leonardroepcke.fallow.core.minutesText
import io.github.leonardroepcke.fallow.core.timesText
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.kit.AppIcon
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.FallowTheme
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.TextInput
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette
import kotlinx.coroutines.delay

private val contentWidth = 480.dp

@Composable
fun BlockScreen(
    block: Decision.Block,
    packageName: String,
    onGrant: (minutes: Int, useEarnedTime: Boolean) -> Unit,
    onLeave: () -> Unit,
    site: String? = null,
) {
    val config by LocalHub.current.config.collectAsStateWithLifecycle()
    if (LocalOnBackPressedDispatcherOwner.current != null) BackHandler(onBack = onLeave)
    FallowTheme(config.preferences.appearance) {
        Column(
            Modifier.fillMaxSize().background(palette.background).safeDrawingPadding().padding(Space.s5),
            verticalArrangement = Arrangement.spacedBy(Space.s4),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.weight(1f).widthIn(max = contentWidth).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.s5, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BlockFacts(block, packageName, site)
                if (block.cause != Cause.ByGuard) BlockOptions(block, onGrant)
            }
            Button("Leave", onLeave, Modifier.widthIn(max = contentWidth).fillMaxWidth())
        }
    }
}

@Composable
private fun BlockFacts(block: Decision.Block, packageName: String, site: String?) {
    val hub = LocalHub.current
    val apps by hub.apps.collectAsStateWithLifecycle()
    val today by hub.today.collectAsStateWithLifecycle()
    val now by rememberNow(5000)
    val name = site ?: apps.firstOrNull { it.packageName == packageName }?.label ?: "This app"
    val usage = today.apps[packageName]?.takeIf { site == null }
    val until = block.until
    Column(
        verticalArrangement = Arrangement.spacedBy(Space.s2),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(packageName, size = Space.s8)
        Text(name, Modifier.semantics { heading() }, Type.title, align = TextAlign.Center)
        (block.cause as? Cause.ByRule)?.takeIf { it.rule.name != name }?.let {
            Text(it.rule.name, style = Type.label, color = palette.muted, align = TextAlign.Center)
        }
        Text(block.reason, align = TextAlign.Center)
        if (until != null) {
            Text("Available again ${describeInstant(until, now)}", style = Type.label, align = TextAlign.Center)
        }
        if (usage != null && block.cause != Cause.ByGuard) {
            val text = "Today: ${formatDuration(usage.millis)}, opened ${timesText(usage.opens)}"
            Text(text, style = Type.sm, color = palette.muted, align = TextAlign.Center)
        }
    }
}

@Composable
private fun BlockOptions(block: Decision.Block, onGrant: (Int, Boolean) -> Unit) {
    val config by LocalHub.current.config.collectAsStateWithLifecycle()
    when (val bypass = block.bypass) {
        is Bypass.Wait -> WaitOption(bypass) { onGrant(it, false) }
        is Bypass.Challenge -> ChallengeOption(bypass) { onGrant(it, false) }
        Bypass.None -> {
            val spent = isFirm(block, config)
            val text = if (spent) "Today's extra minutes are used up." else "This block gives no extra time."
            Text(text, style = Type.sm, color = palette.muted, align = TextAlign.Center)
        }
    }
    if (block.earnedMinutesUsable > 0) {
        OptionCard("Use earned time", "You have ${minutesText(block.earnedMinutesUsable)} from focus sessions.") {
            MinuteButtons(earnedOptions(block.earnedMinutesUsable)) { onGrant(it, true) }
        }
    }
}

@Composable
private fun OptionCard(title: String, text: String?, content: @Composable () -> Unit) {
    Card {
        Stacked {
            Text(title, style = Type.label)
            if (text != null) Text(text, style = Type.sm, color = palette.muted)
            content()
        }
    }
}

@Composable
private fun rememberSecondsLeft(seconds: Int): Int {
    var left by remember(seconds) { mutableIntStateOf(seconds) }
    var visible by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) {
        visible = true
        onStopOrDispose { visible = false }
    }
    LaunchedEffect(visible, seconds) {
        left = seconds
        while (visible && left > 0) {
            delay(1000)
            left -= 1
        }
    }
    return left
}

@Composable
private fun WaitOption(bypass: Bypass.Wait, onGrant: (Int) -> Unit) {
    val left = rememberSecondsLeft(bypass.seconds)
    val opensOnly = bypass.minuteOptions.isEmpty()
    val title = if (opensOnly) "Open it anyway" else "More time"
    when {
        left > 0 -> OptionCard(title, "Possible in $left s. The countdown starts again if you leave this screen.") {}
        opensOnly -> Button("Open", { onGrant(0) }, Modifier.fillMaxWidth(), kind = ButtonKind.SECONDARY)
        else -> OptionCard(title, "How long do you need?") { MinuteButtons(bypass.minuteOptions, onGrant) }
    }
}

@Composable
private fun ChallengeOption(bypass: Bypass.Challenge, onGrant: (Int) -> Unit) {
    var typed by remember(bypass.phrase) { mutableStateOf("") }
    var pasted by remember(bypass.phrase) { mutableStateOf(false) }
    val matches = matchesPhrase(typed, bypass.phrase)
    OptionCard("More time", "Type this sentence. ${minutesText(bypass.minutesLeftToday)} of extra time left today.") {
        Text(bypass.phrase)
        TextInput(
            value = typed,
            onChange = { next ->
                pasted = !isTyped(typed, next)
                if (!pasted) typed = next
            },
            label = "Sentence",
            error = if (pasted) "Type it letter by letter. Pasting does not work here." else null,
            keyboard = KeyboardType.Password,
        )
        if (matches) MinuteButtons(bypass.minuteOptions.filter { it <= bypass.minutesLeftToday }, onGrant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MinuteButtons(options: List<Int>, onChoose: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
        options.forEach { minutes ->
            Button(minutesText(minutes), { onChoose(minutes) }, kind = ButtonKind.SECONDARY, small = true)
        }
    }
}
