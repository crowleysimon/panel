package com.crowleysimon.panel.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.StateFlow

/** Compose-runtime collection: our stateIn(Eagerly) StateFlows need no lifecycle scope. */
@Composable
fun <T> StateFlow<T>.collectAsCompatState(): State<T> = collectAsState()
