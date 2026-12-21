package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.AppInfo
import io.github.leonardroepcke.fallow.core.ChangeResult
import io.github.leonardroepcke.fallow.core.ConditionKind
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.DraftField
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.RuleDraft
import io.github.leonardroepcke.fallow.core.RuleTemplate
import io.github.leonardroepcke.fallow.core.Strictness
import io.github.leonardroepcke.fallow.core.Target
import io.github.leonardroepcke.fallow.core.appTargets
import io.github.leonardroepcke.fallow.core.coversApps
import io.github.leonardroepcke.fallow.core.draftFrom
import io.github.leonardroepcke.fallow.core.draftOf
import io.github.leonardroepcke.fallow.core.everyDay
import io.github.leonardroepcke.fallow.core.hasNoEnd
import io.github.leonardroepcke.fallow.core.hoursText
import io.github.leonardroepcke.fallow.core.needsAccessibility
import io.github.leonardroepcke.fallow.core.packagesOf
import io.github.leonardroepcke.fallow.core.ruleOf
import io.github.leonardroepcke.fallow.core.ruleProblems
import io.github.leonardroepcke.fallow.core.ruleSummary
import io.github.leonardroepcke.fallow.core.suggestedName
import io.github.leonardroepcke.fallow.core.withRule
import io.github.leonardroepcke.fallow.core.withoutRule
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.jsonSaver
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.HoldButton
import io.github.leonardroepcke.fallow.ui.kit.Notice
import io.github.leonardroepcke.fallow.ui.kit.NoticeTone
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Segmented
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.TextInput
import io.github.leonardroepcke.fallow.ui.kit.WeekdayPicker
import io.github.leonardroepcke.fallow.ui.kit.palette
import java.util.UUID

private fun firstDraft(
    config: Config,
    apps: List<AppInfo>,
    ruleId: String?,
    presetPackage: String?,
    template: RuleTemplate?,
): RuleDraft {
    val existing = config.rules.firstOrNull { it.id == ruleId }
    val id = ruleId ?: UUID.randomUUID().toString()
    return when {
        existing != null -> draftOf(existing)
        template != null -> draftFrom(template, id, apps)
        presetPackage != null -> RuleDraft(id, targets = listOf(Target.App(presetPackage)))
        else -> RuleDraft(id)
    }
}

@Composable
fun RuleEditorScreen(ruleId: String?, presetPackage: String?, template: RuleTemplate? = null) {
    val hub = LocalHub.current
    val config by hub.config.collectAsStateWithLifecycle()
    val apps by hub.apps.collectAsStateWithLifecycle()
    val saver = jsonSaver(RuleDraft.serializer())
    val initial by rememberSaveable(stateSaver = saver) {
        mutableStateOf(firstDraft(config, apps, ruleId, presetPackage, template))
    }
    var draft by rememberSaveable(stateSaver = saver) { mutableStateOf(initial) }
    var picking by rememberSaveable { mutableStateOf(false) }
    Swapped(picking) {
        if (picking) {
            RuleTargetPicker(draft, { draft = it }) { picking = false }
        } else {
            WithChanges { changes ->
                RuleForm(draft, initial, { draft = it }, { picking = true }, changes)
            }
        }
    }
}

@Composable
private fun RuleTargetPicker(draft: RuleDraft, onChange: (RuleDraft) -> Unit, onDone: () -> Unit) {
    if (draft.coversEverything) {
        PackagePickerScreen(
            title = "Never block",
            selected = draft.excludedPackages,
            onChange = { onChange(draft.copy(excludedPackages = it)) },
            onDone = onDone,
        )
    } else {
        TargetPickerScreen(
            title = "What the rule covers",
            kinds = TargetKind.entries,
            selected = draft.targets,
            onChange = { onChange(draft.copy(targets = it)) },
            onDone = onDone,
        )
    }
}

@Composable
private fun RuleForm(
    draft: RuleDraft,
    initial: RuleDraft,
    onChange: (RuleDraft) -> Unit,
    onPick: () -> Unit,
    changes: Changes,
) {
    val hub = LocalHub.current
    val navigator = LocalNavigator.current
    val config by hub.config.collectAsStateWithLifecycle()
    val apps by hub.apps.collectAsStateWithLifecycle()
    var tried by rememberSaveable { mutableStateOf(false) }
    val exists = config.rules.any { it.id == draft.id }
    val problems = ruleProblems(draft)
    val shown = if (tried) problems else emptyMap()
    val leave = { result: ChangeResult -> if (result !is ChangeResult.Refused) navigator.back() }
    val save = {
        tried = true
        val rule = ruleOf(draft, config, apps)
        if (problems.isEmpty()) changes.change("Rule saved.", leave) { withRule(it, rule) }
    }
    EditorFrame(if (exists) "Edit rule" else "New rule", draft != initial, shown.values.firstOrNull(), save) {
        item(key = "targets") { TargetSection(draft, shown[DraftField.TARGETS], onChange, onPick) }
        item(key = "condition") { ConditionSection(draft, onChange) }
        if (draft.kind == ConditionKind.SCHEDULE) {
            item(
                key = "windows"
            ) { WindowsSection(draft.windows, shown[DraftField.WINDOWS]) { onChange(draft.copy(windows = it)) } }
        }
        if (draft.kind != ConditionKind.SCHEDULE || draft.days != everyDay) {
            item(key = "days") { DaysSection(draft, shown[DraftField.DAYS], onChange) }
        }
        bypassItems(draft, onChange, config)
        item(key = "name") {
            TextInput(
                value = draft.name,
                onChange = { onChange(draft.copy(name = it)) },
                label = "Name",
                placeholder = suggestedName(draft, config, apps),
            )
        }
        if (problems.isEmpty()) {
            item(key = "summary") { SummarySection(ruleSummary(ruleOf(draft, config, apps), config, apps)) }
        }
        if (exists) {
            item(key = "delete") {
                HoldButton(
                    text = "Hold to delete this rule",
                    onConfirm = { changes.change("Rule deleted.", leave) { withoutRule(it, draft.id) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun TargetSection(draft: RuleDraft, error: String?, onChange: (RuleDraft) -> Unit, onPick: () -> Unit) {
    val everything = draft.coversEverything
    Stacked {
        SectionHeading("What")
        Segmented(
            options = listOf(false to "Only chosen", true to "Everything except"),
            selected = everything,
            onSelect = { onChange(draft.copy(coversEverything = it)) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (everything) {
            Text(
                "Covers every app. Phone, home screen and system settings always stay open.",
                color = palette.muted,
            )
            TargetRows(appTargets(draft.excludedPackages)) { target ->
                onChange(draft.copy(excludedPackages = draft.excludedPackages - packagesOf(listOf(target))))
            }
        } else {
            TargetRows(draft.targets) { onChange(draft.copy(targets = draft.targets - it)) }
        }
        FieldError(error)
        val label = if (everything) "Choose exceptions" else "Choose apps, groups or websites"
        Button(label, onPick, Modifier.fillMaxWidth(), kind = ButtonKind.SECONDARY)
        if (!everything && needsAccessibility(draft.targets)) {
            PermissionHint(
                Permission.ACCESSIBILITY,
                "Websites and in-app sections are only blocked with accessibility access.",
            )
        }
    }
}

@Composable
private fun DaysSection(draft: RuleDraft, error: String?, onChange: (RuleDraft) -> Unit) {
    Stacked {
        SectionHeading("Days")
        WeekdayPicker(draft.days, { onChange(draft.copy(days = it)) })
        FieldError(error)
    }
}

private fun LazyListScope.bypassItems(draft: RuleDraft, onChange: (RuleDraft) -> Unit, config: Config) {
    if (draft.kind != ConditionKind.OPEN_DELAY) {
        item(key = "strictness") {
            Stacked {
                SectionHeading("When it blocks")
                StrictnessOptions(draft.strictness, draft.extraMinutesPerDay) { onChange(draft.copy(strictness = it)) }
                if (draft.strictness == Strictness.STRICT && hasNoEnd(draft)) {
                    val wait = hoursText(config.strictMode.cooldownHours)
                    Notice(
                        "This rule never ends. To delete it or make it weaker later, you have to wait $wait, " +
                            "also when strict mode is off.",
                        NoticeTone.WARNING,
                    )
                }
            }
        }
    }
    item(key = "extras") { ExtrasSection(draft, onChange, config.goals.earnedMinutesPerFocusHour) }
}

@Composable
private fun ExtrasSection(draft: RuleDraft, onChange: (RuleDraft) -> Unit, earnedPerHour: Int) {
    val targets = if (draft.coversEverything) listOf(Target.EveryApp) else draft.targets
    val earnedText = if (earnedPerHour > 0) {
        "Every focused hour earns $earnedPerHour min. You can spend them here, also when the rule is strict."
    } else {
        "Earning is turned off. Set the minutes per focus hour in settings."
    }
    Stacked {
        Card {
            if (draft.strictness == Strictness.FIRM && draft.kind != ConditionKind.OPEN_DELAY) {
                StepperRow("Extra time per day", draft.extraMinutesPerDay, 1..120, 5) {
                    onChange(draft.copy(extraMinutesPerDay = it))
                }
                Divider()
            }
            SwitchRow("Accept earned time", earnedText, draft.acceptsEarnedTime) {
                onChange(draft.copy(acceptsEarnedTime = it))
            }
            if (coversApps(targets)) {
                Divider()
                SwitchRow(
                    "Mute notifications",
                    "Hides notifications of these apps while they are blocked.",
                    draft.mutesNotifications
                ) {
                    onChange(draft.copy(mutesNotifications = it))
                }
            }
        }
        if (draft.mutesNotifications && coversApps(targets)) {
            PermissionHint(Permission.NOTIFICATION_ACCESS, "Muting needs access to notifications.")
        }
    }
}

@Composable
private fun SummarySection(text: String) {
    Stacked {
        SectionHeading("In short")
        Card { Text(text) }
    }
}
