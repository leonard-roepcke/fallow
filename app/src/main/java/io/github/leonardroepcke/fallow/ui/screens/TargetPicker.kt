package io.github.leonardroepcke.fallow.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.AppInfo
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.Section
import io.github.leonardroepcke.fallow.core.Target
import io.github.leonardroepcke.fallow.core.appTargets
import io.github.leonardroepcke.fallow.core.appsByUse
import io.github.leonardroepcke.fallow.core.categoryName
import io.github.leonardroepcke.fallow.core.categorySuggestions
import io.github.leonardroepcke.fallow.core.describeTarget
import io.github.leonardroepcke.fallow.core.formatDuration
import io.github.leonardroepcke.fallow.core.millisByPackage
import io.github.leonardroepcke.fallow.core.normalizeDomain
import io.github.leonardroepcke.fallow.core.packagesOf
import io.github.leonardroepcke.fallow.core.toggled
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.Route
import io.github.leonardroepcke.fallow.ui.kit.AppIcon
import io.github.leonardroepcke.fallow.ui.kit.Button
import io.github.leonardroepcke.fallow.ui.kit.ButtonKind
import io.github.leonardroepcke.fallow.ui.kit.Card
import io.github.leonardroepcke.fallow.ui.kit.Chip
import io.github.leonardroepcke.fallow.ui.kit.Divider
import io.github.leonardroepcke.fallow.ui.kit.EmptyState
import io.github.leonardroepcke.fallow.ui.kit.Glyph
import io.github.leonardroepcke.fallow.ui.kit.Icon
import io.github.leonardroepcke.fallow.ui.kit.IconButton
import io.github.leonardroepcke.fallow.ui.kit.Screen
import io.github.leonardroepcke.fallow.ui.kit.Segmented
import io.github.leonardroepcke.fallow.ui.kit.SettingRow
import io.github.leonardroepcke.fallow.ui.kit.Skeleton
import io.github.leonardroepcke.fallow.ui.kit.Space
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.TextInput
import io.github.leonardroepcke.fallow.ui.kit.palette

enum class TargetKind(val title: String) {
    APPS("Apps"),
    GROUPS("Groups"),
    SITES("Websites"),
    SECTIONS("In-app"),
}

private val commonSites = listOf("youtube.com", "reddit.com", "instagram.com", "x.com", "tiktok.com", "facebook.com")

data class AppChoices(val apps: List<AppInfo>, val use: Map<String, Long>)

@Composable
fun rememberAppChoices(): State<AppChoices?> {
    val hub = LocalHub.current
    val ownPackage = LocalContext.current.packageName
    val apps by hub.apps.collectAsStateWithLifecycle()
    val pickable = remember(apps) { apps.filter { !it.isEssential && it.packageName != ownPackage } }
    return produceState<AppChoices?>(null, pickable) {
        if (pickable.isEmpty()) return@produceState
        value = AppChoices(pickable, millisByPackage(hub.history(7)))
    }
}

fun LazyListScope.appItems(
    choices: AppChoices?,
    query: String,
    onQuery: (String) -> Unit,
    selected: Set<String>,
    onChange: (Set<String>) -> Unit,
) {
    item(key = "search") { TextInput(query, onQuery, placeholder = "Search apps", leading = Glyph.SEARCH) }
    if (choices == null) {
        items(6) { Skeleton() }
        return
    }
    if (query.isBlank()) item(key = "categories") { CategoryChips(choices.apps, selected, onChange) }
    val found = appsByUse(choices.apps, choices.use, query)
    if (found.isEmpty()) item(key = "none") { EmptyState("No app found", "No installed app matches \"$query\".") }
    items(found, key = { it.packageName }) { app ->
        val checked = app.packageName in selected
        CheckRow(
            title = app.label,
            description = useText(choices.use[app.packageName] ?: 0),
            checked = checked,
            onToggle = { onChange(if (checked) selected - app.packageName else selected + app.packageName) },
            leading = { AppIcon(app.packageName) },
        )
    }
}

private fun useText(millis: Long): String =
    if (millis < 60_000) "Not used in the last 7 days" else "${formatDuration(millis)} in the last 7 days"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChips(apps: List<AppInfo>, selected: Set<String>, onChange: (Set<String>) -> Unit) {
    val suggestions = categorySuggestions(apps, selected)
    if (suggestions.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
        suggestions.forEach { (category, packages) ->
            Chip("Add ${categoryName(category).lowercase()} (${packages.size})", false, {
                onChange(selected + packages)
            })
        }
    }
}

@Composable
fun TargetPickerScreen(
    title: String,
    kinds: List<TargetKind>,
    selected: List<Target>,
    onChange: (List<Target>) -> Unit,
    onDone: () -> Unit,
) {
    val config by LocalHub.current.config.collectAsStateWithLifecycle()
    val choices by rememberAppChoices()
    var kind by rememberSaveable { mutableStateOf(kinds.first()) }
    var query by rememberSaveable { mutableStateOf("") }
    val close = {
        query = ""
        onDone()
    }
    BackHandler(onBack = close)
    Screen(
        title = title,
        onBack = close,
        footer = { Button(doneText(selected.size), close, Modifier.fillMaxWidth()) },
    ) {
        if (kinds.size > 1) {
            item(key = "kinds") {
                Segmented(kinds.map { it to it.title }, kind, { kind = it }, Modifier.fillMaxWidth())
            }
        }
        when (kind) {
            TargetKind.APPS -> appItems(choices, query, { query = it }, packagesOf(selected)) { packages ->
                onChange(
                    selected.filter { it !is Target.App || it.packageName in packages } +
                        appTargets(packages - packagesOf(selected))
                )
            }
            TargetKind.GROUPS -> item(key = "groups") { GroupChoices(config, selected, onChange) }
            TargetKind.SITES -> item(key = "sites") { SiteChoices(selected, onChange) }
            TargetKind.SECTIONS -> item(key = "sections") { SectionChoices(config, selected, onChange) }
        }
    }
}

private fun doneText(count: Int): String = if (count == 0) "Done" else "Done, $count chosen"

@Composable
fun PackagePickerScreen(
    title: String,
    selected: Set<String>,
    onChange: (Set<String>) -> Unit,
    onDone: () -> Unit,
) {
    TargetPickerScreen(title, listOf(TargetKind.APPS), appTargets(selected), { onChange(packagesOf(it)) }, onDone)
}

@Composable
private fun GroupChoices(config: Config, selected: List<Target>, onChange: (List<Target>) -> Unit) {
    val navigator = LocalNavigator.current
    Stacked {
        if (config.groups.isEmpty()) {
            EmptyState("No groups yet", "A group holds several apps, so one rule can cover all of them.")
        } else {
            Card {
                config.groups.forEachIndexed { i, group ->
                    val target = Target.Group(group.id)
                    if (i > 0) Divider()
                    CheckRow(group.name, appCount(group.packages.size), target in selected, {
                        onChange(toggled(selected, target))
                    })
                }
            }
        }
        Button("New group", { navigator.open(Route.GroupEditor(null)) }, kind = ButtonKind.SECONDARY)
    }
}

fun appCount(count: Int): String = if (count == 1) "1 app" else "$count apps"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SiteChoices(selected: List<Target>, onChange: (List<Target>) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    val sites = selected.filterIsInstance<Target.Site>()
    val add = {
        val domain = normalizeDomain(text)
        invalid = domain == null
        if (domain != null) {
            onChange((selected + Target.Site(domain)).distinct())
            text = ""
        }
    }
    Stacked {
        PermissionHint(Permission.ACCESSIBILITY, "Websites are only recognised with accessibility access.")
        TextInput(
            value = text,
            onChange = {
                text = it
                invalid = false
            },
            label = "Website",
            placeholder = "example.com",
            error = if (invalid) "Enter an address like example.com." else null,
            keyboard = KeyboardType.Uri,
        )
        Button("Add website", add, kind = ButtonKind.SECONDARY, enabled = text.isNotBlank())
        Text("Pages below an address, such as m.example.com, are included.", color = palette.muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2)) {
            commonSites.filter { Target.Site(it) !in selected }.forEach { domain ->
                Chip(domain, false, { onChange(selected + Target.Site(domain)) })
            }
        }
        if (sites.isNotEmpty()) TargetRows(sites) { onChange(selected - it) }
    }
}

@Composable
private fun SectionChoices(config: Config, selected: List<Target>, onChange: (List<Target>) -> Unit) {
    Stacked {
        PermissionHint(Permission.ACCESSIBILITY, "Parts of an app are only recognised with accessibility access.")
        Card {
            Section.entries.map { Target.InApp(it) }.forEachIndexed { i, target ->
                if (i > 0) Divider()
                CheckRow(describeTarget(target, config, emptyList()), null, target in selected, {
                    onChange(toggled(selected, target))
                })
            }
        }
        Text("The rest of the app stays open.", color = palette.muted)
    }
}

@Composable
private fun TargetIcon(target: Target) {
    when (target) {
        is Target.App -> AppIcon(target.packageName)
        is Target.Group -> Icon(Glyph.FOLDER)
        is Target.Site -> Icon(Glyph.GLOBE)
        is Target.InApp -> Icon(Glyph.PLAY)
        Target.EveryApp -> Icon(Glyph.PHONE)
    }
}

@Composable
fun TargetRows(targets: List<Target>, onRemove: (Target) -> Unit) {
    val hub = LocalHub.current
    val config by hub.config.collectAsStateWithLifecycle()
    val apps by hub.apps.collectAsStateWithLifecycle()
    if (targets.isEmpty()) return
    Card {
        targets.forEachIndexed { i, target ->
            val name = describeTarget(target, config, apps)
            if (i > 0) Divider()
            SettingRow(
                title = name,
                leading = { TargetIcon(target) },
                trailing = { IconButton(Glyph.CLOSE, "Remove $name", { onRemove(target) }) },
            )
        }
    }
}
