package io.github.leonardroepcke.fallow.ui.screens

import androidx.compose.runtime.Composable
import io.github.leonardroepcke.fallow.core.Decision

@Composable
fun BlockScreen(
    block: Decision.Block,
    packageName: String,
    onGrant: (minutes: Int, useEarnedTime: Boolean) -> Unit,
    onLeave: () -> Unit,
): Unit = TODO()
