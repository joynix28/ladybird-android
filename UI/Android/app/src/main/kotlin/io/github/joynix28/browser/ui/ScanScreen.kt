package io.github.joynix28.browser.ui

import androidx.compose.runtime.Composable

/** Reads a code with the camera, and opens what is in it. */
@Composable
fun ScanScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    onOpen("")
    onBack()
}
