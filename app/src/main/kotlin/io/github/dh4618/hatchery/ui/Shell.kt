package io.github.dh4618.hatchery.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

@Composable
fun AppShell() {
    Text(LocalLang.current.t("app.name"))
}
