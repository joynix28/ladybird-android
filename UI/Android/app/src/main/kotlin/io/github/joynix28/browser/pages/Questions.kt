// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.Question
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the pages wait for the user to answer, the oldest first. */
class Questions(private val answerWithoutUser: (Question) -> Boolean) {
    private val _waiting = MutableStateFlow<List<Question>>(emptyList())
    val waiting: StateFlow<List<Question>> = _waiting.asStateFlow()

    fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.QuestionAsked ->
                if (!answerWithoutUser(event.question)) _waiting.update { it + event.question }
            is EngineEvent.QuestionWithdrawn -> remove(event.id)
            EngineEvent.Stopped -> _waiting.value = emptyList()
            else -> {}
        }
    }

    /** The question was answered, so it is no longer shown. */
    fun remove(id: Long) = _waiting.update { questions -> questions.filterNot { it.id == id } }
}
