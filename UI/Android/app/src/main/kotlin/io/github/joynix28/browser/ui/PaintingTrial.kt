// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.joynix28.browser.R
import kotlinx.coroutines.delay

/**
 * Asks whether the page is there, now that the graphics chip makes its pictures. Whoever sees no page needs not find the way back:
 * without an answer, all is as it was before.
 */
@Composable
fun PaintingTrial(onAnswer: (isThere: Boolean) -> Unit, modifier: Modifier = Modifier) {
    val seconds by produceState(TIME_TO_ANSWER) {
        while (value > 0) {
            delay(1000)
            value -= 1
        }
        onAnswer(false)
    }
    Surface(
        modifier.fillMaxWidth().padding(12.dp).testTag("painting_trial"),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.trial_question), style = MaterialTheme.typography.titleLargeEmphasized)
            Text(stringResource(R.string.trial_question_text, seconds), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OtherButton({ onAnswer(false) }, modifier = Modifier.weight(1f).testTag("trial_no")) {
                    Text(stringResource(R.string.trial_no))
                }
                MainButton({ onAnswer(true) }, modifier = Modifier.weight(1f).testTag("trial_yes")) {
                    Text(stringResource(R.string.trial_yes))
                }
            }
        }
    }
}

private const val TIME_TO_ANSWER = 25
