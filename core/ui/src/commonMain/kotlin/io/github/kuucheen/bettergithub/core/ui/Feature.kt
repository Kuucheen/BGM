package io.github.kuucheen.bettergithub.core.ui

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import org.koin.core.module.Module

/** What a feature module contributes to the app: its dependencies and the screens for its routes. */
class Feature(val module: Module, val entries: EntryProviderScope<NavKey>.() -> Unit)
