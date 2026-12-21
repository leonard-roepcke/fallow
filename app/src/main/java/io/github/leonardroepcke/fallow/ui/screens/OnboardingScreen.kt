package io.github.leonardroepcke.fallow.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.RuleDraft
import io.github.leonardroepcke.fallow.core.appTargets
import io.github.leonardroepcke.fallow.core.finishedOnboarding
import io.github.leonardroepcke.fallow.core.packagesOf
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.jsonSaver
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.ProgressBar
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.SettingRow
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette
import java.util.UUID

private const val STEPS = 4
private const val LAST_STEP = STEPS - 1

@Composable
fun OnboardingScreen() {
    val hub = LocalHub.current
    val apps by hub.apps.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var goal by rememberSaveable { mutableIntStateOf(180) }
    var keepsGoal by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(stateSaver = jsonSaver(RuleDraft.serializer())) {
        mutableStateOf(RuleDraft(UUID.randomUUID().toString(), name = "Distracting apps"))
    }
    val finish = { limited: RuleDraft?, changes: Changes ->
        changes.change { finishedOnboarding(it, goal.takeIf { keepsGoal }, limited, apps) }
    }
    BackHandler(enabled = step > 0) { step -= 1 }
    WithChanges { changes ->
        rememberSaveableStateHolder().SaveableStateProvider(step) {
            when (step) {
                0 -> IntroStep { step = 1 }
                1 -> PermissionStep { step = 2 }
                2 -> GoalStep(goal, { goal = it }) { keeps ->
                    keepsGoal = keeps
                    step = LAST_STEP
                }
                else -> AppsStep(draft, { draft = it }) { limited -> finish(limited, changes) }
            }
        }
    }
}

@Composable
private fun StepFrame(
    step: Int,
    title: String,
    next: String,
    onNext: () -> Unit,
    onSkip: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    Screen(
        title = title,
        footer = {
            Stacked {
                Button(next, onNext, Modifier.fillMaxWidth(), enabled = enabled)
                if (onSkip != null) Button("Skip", onSkip, Modifier.fillMaxWidth(), kind = ButtonKind.GHOST)
            }
        },
    ) {
        item(key = "step") {
            Stacked {
                Text("Step ${step + 1} of $STEPS", style = Type.sm, color = palette.muted)
                ProgressBar((step + 1f) / STEPS, Modifier.fillMaxWidth())
            }
        }
        content()
    }
}

@Composable
private fun IntroStep(onNext: () -> Unit) {
    StepFrame(0, "Fallow", "Set up", onNext) {
        item {
            Text("Fallow shows how much you use your phone and blocks apps by rules you set.")
        }
        item {
            Card {
                SettingRow("Statistics", description = "Time, opens and unlocks per app, day and week.")
                Divider()
                SettingRow("Rules", description = "Limits, fixed hours and pauses for apps, websites and short videos.")
                Divider()
                SettingRow("Focus and bedtime", description = "Sessions with breaks, and quiet hours at night.")
            }
        }
        item {
            Text(
                "All data stays on this phone. Fallow has no internet permission, no account and no ads.",
                color = palette.muted,
            )
        }
    }
}

@Composable
private fun PermissionStep(onNext: () -> Unit) {
    val hub = LocalHub.current
    val granted by hub.permissions.collectAsStateWithLifecycle()
    val hasUsage = Permission.USAGE_ACCESS in granted
    val next = if (hasUsage) "Continue" else "Allow usage access"
    RefreshOnResume()
    StepFrame(1, "Permissions", next, { if (hasUsage) onNext() else hub.request(Permission.USAGE_ACCESS) }) {
        item { Text("Android asks for each one on its own page. Come back here after each step.") }
        item { PermissionRows(requiredPermissions + Permission.POST_NOTIFICATIONS, granted) }
        item {
            Text(
                "Only usage access is needed to go on. Without display over other apps, nothing can be blocked. " +
                    "Websites and short videos need accessibility access, which you can allow later in settings.",
                style = Type.sm,
                color = palette.muted,
            )
        }
    }
}

@Composable
private fun GoalStep(goal: Int, onChange: (Int) -> Unit, onNext: (Boolean) -> Unit) {
    StepFrame(2, "Daily goal", "Continue", { onNext(true) }, { onNext(false) }) {
        item { Text("How much screen time per day is fine for you? This only counts, it blocks nothing.") }
        item { Card { StepperRow("Screen time", goal, 15..960, 15, onChange = onChange) } }
    }
}

@Composable
private fun AppsStep(draft: RuleDraft, onChange: (RuleDraft) -> Unit, onFinish: (RuleDraft?) -> Unit) {
    val choices by rememberAppChoices()
    var query by rememberSaveable { mutableStateOf("") }
    val selected = packagesOf(draft.targets)
    StepFrame(
        step = LAST_STEP,
        title = "First limit",
        next = "Finish",
        onNext = { onFinish(draft) },
        onSkip = { onFinish(null) },
        enabled = selected.isNotEmpty(),
    ) {
        item { Text("Choose the apps that distract you. They share one time limit, which you can change later.") }
        item {
            Card {
                StepperRow("Time per day", draft.dailyMinutes, 5..720, 5, "For all chosen apps together.") {
                    onChange(draft.copy(dailyMinutes = it))
                }
            }
        }
        appItems(choices, query, { query = it }, selected) { onChange(draft.copy(targets = appTargets(it))) }
    }
}
