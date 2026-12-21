package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.leonardroepcke.fallow.core.AppGroup
import io.github.leonardroepcke.fallow.core.ChangeResult
import io.github.leonardroepcke.fallow.core.Config
import io.github.leonardroepcke.fallow.core.DraftField
import io.github.leonardroepcke.fallow.core.groupProblems
import io.github.leonardroepcke.fallow.core.joinNames
import io.github.leonardroepcke.fallow.core.rulesOnlyUsing
import io.github.leonardroepcke.fallow.core.withGroup
import io.github.leonardroepcke.fallow.core.withoutGroup
import io.github.leonardroepcke.fallow.ui.LocalHub
import io.github.leonardroepcke.fallow.ui.LocalNavigator
import io.github.leonardroepcke.fallow.ui.jsonSaver
import io.github.leonardroepcke.fallow.ui.kit.HoldButton
import io.github.leonardroepcke.fallow.ui.kit.SectionHeading
import io.github.leonardroepcke.fallow.ui.kit.Text
import io.github.leonardroepcke.fallow.ui.kit.TextInput
import io.github.leonardroepcke.fallow.ui.kit.Type
import io.github.leonardroepcke.fallow.ui.kit.palette
import java.util.UUID

private fun firstGroup(config: Config, groupId: String?): AppGroup =
    config.groups.firstOrNull { it.id == groupId } ?: AppGroup(groupId ?: UUID.randomUUID().toString(), "")

@Composable
fun GroupEditorScreen(groupId: String?) {
    val config by LocalHub.current.config.collectAsStateWithLifecycle()
    val saver = jsonSaver(AppGroup.serializer())
    val initial by rememberSaveable(stateSaver = saver) { mutableStateOf(firstGroup(config, groupId)) }
    var group by rememberSaveable(stateSaver = saver) { mutableStateOf(initial) }
    WithChanges { changes -> GroupForm(group, initial, { group = it }, config, changes) }
}

@Composable
private fun GroupForm(
    group: AppGroup,
    initial: AppGroup,
    onChange: (AppGroup) -> Unit,
    config: Config,
    changes: Changes,
) {
    val navigator = LocalNavigator.current
    val choices by rememberAppChoices()
    var query by rememberSaveable { mutableStateOf("") }
    var tried by rememberSaveable { mutableStateOf(false) }
    val exists = config.groups.any { it.id == group.id }
    val problems = groupProblems(group, config)
    val shown = if (tried) problems else emptyMap()
    val leave = { result: ChangeResult -> if (result !is ChangeResult.Refused) navigator.back() }
    val save = {
        tried = true
        if (problems.isEmpty()) changes.change("Group saved.", leave) { withGroup(it, group) }
    }
    EditorFrame(if (exists) "Edit group" else "New group", group != initial, shown.values.firstOrNull(), save) {
        item(key = "name") {
            TextInput(
                value = group.name,
                onChange = { onChange(group.copy(name = it)) },
                label = "Name",
                placeholder = "Social media",
                error = shown[DraftField.NAME],
            )
        }
        if (exists) {
            item(key = "delete") {
                DeleteGroup(config, group) { changes.change("Group deleted.", leave) { withoutGroup(it, group.id) } }
            }
        }
        item(key = "heading") { SectionHeading("Apps, ${group.packages.size} chosen") }
        appItems(choices, query, { query = it }, group.packages) { onChange(group.copy(packages = it)) }
    }
}

@Composable
private fun DeleteGroup(config: Config, group: AppGroup, onDelete: () -> Unit) {
    val rules = rulesOnlyUsing(config, group.id)
    Stacked {
        if (rules.isNotEmpty()) {
            Text(
                "Deleting this group also deletes ${joinNames(rules.map { it.name })}.",
                style = Type.sm,
                color = palette.muted,
            )
        }
        HoldButton("Hold to delete this group", onDelete, Modifier.fillMaxWidth())
    }
}
