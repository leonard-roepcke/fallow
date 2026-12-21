package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.Moment
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.Rule
import io.github.leonardroepcke.fallow.core.RuleTemplate
import io.github.leonardroepcke.fallow.core.describeInstant
import io.github.leonardroepcke.fallow.core.describeTarget
import io.github.leonardroepcke.fallow.core.minutesText
import io.github.leonardroepcke.fallow.core.ruleProgress
import io.github.leonardroepcke.fallow.core.shortNames
import io.github.leonardroepcke.fallow.core.unusedTemplates
import io.github.leonardroepcke.fallow.core.withRuleEnabled
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.Route
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.EmptyState
import io.github.leonardroepcke.fallow.ui.kit.Glyph
import io.github.leonardroepcke.fallow.ui.kit.Notice
import io.github.leonardroepcke.fallow.ui.kit.NoticeTone
import io.github.leonardroepcke.fallow.ui.kit.ProgressBar
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.Switch
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette

@Composable
fun RulesScreen() {
    WithChanges { changes -> RulesContent(changes) }
}

@Composable
private fun RulesContent(changes: Changes) {
    val hub = LocalHub.current
    val navigator = LocalNavigator.current
    val config by hub.config.collectAsStateWithLifecycle()
    val now by rememberNow(5000)
    Screen(
        title = "Rules",
        actions = {
            Button("New rule", { navigator.open(Route.RuleEditor(null)) }, small = true, glyph = Glyph.PLUS)
        },
    ) {
        item(key = "notices") { RuleNotices(config, now) }
        if (config.rules.isEmpty()) {
            item(key = "empty") {
                EmptyState("No rules yet", "A rule limits or blocks apps, websites or parts of an app.")
            }
        }
        items(config.rules, key = { it.id }) { rule ->
            val end = rule.expiresAt
            if (end == null) RuleCard(rule, config, now, changes) else TemporaryBlock(rule, end, now)
        }
        val templates = unusedTemplates(config.rules)
        if (templates.isNotEmpty()) item(key = "templates") { Templates(templates) }
        if (config.rules.any { it.enabled }) item(key = "pause") { PauseSection(config, now, changes) }
        item(key = "groups") { GroupsSection(config) }
    }
}

@Composable
private fun RuleNotices(config: Config, now: Moment) {
    val hub = LocalHub.current
    val runtime by hub.runtime.collectAsStateWithLifecycle()
    val pausedUntil = runtime.rulesPausedUntil?.takeIf { it > now.epochMillis }
    Stacked {
        if (config.rules.isNotEmpty()) {
            PermissionHint(Permission.USAGE_ACCESS, "Rules don't work yet. Fallow can't see which app is open.")
            PermissionHint(Permission.OVERLAY, "Fallow may not show the block screen over other apps yet.")
        }
        PendingNotice(config, now)
        if (pausedUntil != null) {
            Notice(
                text = "Rules are paused, except strict ones. They start again ${describeInstant(pausedUntil, now)}.",
                tone = NoticeTone.WARNING,
                action = { Button("Resume now", hub::resumeRules, kind = ButtonKind.SECONDARY, small = true) },
            )
        }
    }
}

@Composable
private fun RuleCard(rule: Rule, config: Config, now: Moment, changes: Changes) {
    val hub = LocalHub.current
    val navigator = LocalNavigator.current
    val runtime by hub.runtime.collectAsStateWithLifecycle()
    val today by hub.today.collectAsStateWithLifecycle()
    val progress = ruleProgress(rule, config, runtime, today, now)
    val fraction = progress.fraction?.takeIf { rule.enabled }
    Card(onClick = { navigator.open(Route.RuleEditor(rule.id)) }) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(rule.name, style = Type.label)
                Text(if (rule.enabled) progress.status else "Off", style = Type.sm, color = palette.muted)
            }
            Switch(rule.enabled, { enabled ->
                changes.change { withRuleEnabled(it, rule.id, enabled) }
            }, rule.name)
        }
        if (fraction != null) {
            val color = if (fraction >= 1f) palette.danger else palette.accent
            ProgressBar(fraction.coerceIn(0f, 1f), Modifier.fillMaxWidth().padding(top = Space.s3), color)
        }
    }
}

@Composable
private fun TemporaryBlock(rule: Rule, end: Long, now: Moment) {
    val hub = LocalHub.current
    val config by hub.config.collectAsStateWithLifecycle()
    val apps by hub.apps.collectAsStateWithLifecycle()
    val name = shortNames(rule.targets.map { describeTarget(it, config, apps) })
    val until = describeInstant(end, now).removePrefix("at ")
    Card {
        Text(name, style = Type.label)
        Text("Temporary block until $until", style = Type.sm, color = palette.muted)
        Text("It ends by itself and can't be edited.", style = Type.sm, color = palette.muted)
    }
}

@Composable
private fun Templates(templates: List<RuleTemplate>) {
    val navigator = LocalNavigator.current
    Stacked {
        SectionHeading("Start from a template")
        Card {
            templates.forEachIndexed { i, template ->
                if (i > 0) Divider()
                LinkRow(template.title, template.description) {
                    navigator.open(Route.RuleEditor(null, template = template))
                }
            }
        }
    }
}

@Composable
private fun PauseSection(config: Config, now: Moment, changes: Changes) {
    val hub = LocalHub.current
    val runtime by hub.runtime.collectAsStateWithLifecycle()
    if ((runtime.rulesPausedUntil ?: 0) > now.epochMillis) return
    Stacked {
        SectionHeading("Pause rules")
        if (config.strictMode.enabled) {
            Text("Rules can't be paused while strict mode is on.", color = palette.muted)
            return@Stacked
        }
        Text("Strict rules, focus sessions and bedtime keep blocking.", style = Type.sm, color = palette.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            listOf(15, 30, 60).forEach { minutes ->
                Button(
                    text = minutesText(minutes),
                    onClick = {
                        changes.guarded {
                            val message = "Rules are paused for ${minutesText(minutes)}."
                            changes.report(hub.pauseRules(minutes), message)
                        }
                    },
                    kind = ButtonKind.SECONDARY,
                    small = true,
                )
            }
        }
    }
}

@Composable
private fun GroupsSection(config: Config) {
    val navigator = LocalNavigator.current
    Stacked {
        SectionHeading("Groups") {
            Button("New group", { navigator.open(Route.GroupEditor(null)) }, kind = ButtonKind.GHOST, small = true)
        }
        if (config.groups.isEmpty()) {
            Text("A group holds several apps, so one rule can cover all of them.", color = palette.muted)
        } else {
            Card {
                config.groups.forEachIndexed { i, group ->
                    if (i > 0) Divider()
                    LinkRow(group.name, appCount(group.packages.size)) { navigator.open(Route.GroupEditor(group.id)) }
                }
            }
        }
    }
}
