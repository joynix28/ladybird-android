// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.pages

import io.github.joynix28.browser.engine.EngineEvent
import io.github.joynix28.browser.engine.Question
import org.junit.Assert.assertEquals
import org.junit.Test

class QuestionsTest {
    private val questions = Questions { it is Question.ReadClipboard }

    private fun ask(question: Question) = questions.handle(EngineEvent.QuestionAsked(question))

    private val waiting: List<Long>
        get() = questions.waiting.value.map(Question::id)

    @Test
    fun `questions wait in their order`() {
        ask(Question.LeavePage(1, 7))
        ask(Question.Alert(2, 7, "https://example.com", "Hello"))
        assertEquals(listOf(1L, 2L), waiting)
    }

    @Test
    fun `what the browser answers itself does not wait`() {
        ask(Question.ReadClipboard(1))
        assertEquals(emptyList<Long>(), waiting)
    }

    @Test
    fun `an answered question is gone`() {
        ask(Question.LeavePage(1, 7))
        ask(Question.LeavePage(2, 7))
        questions.remove(1)
        assertEquals(listOf(2L), waiting)
    }

    @Test
    fun `a question that the page no longer asks is gone`() {
        ask(Question.LeavePage(1, 7))
        questions.handle(EngineEvent.QuestionWithdrawn(1))
        assertEquals(emptyList<Long>(), waiting)
    }

    @Test
    fun `withdrawing a question that was never asked changes nothing`() {
        ask(Question.LeavePage(1, 7))
        questions.handle(EngineEvent.QuestionWithdrawn(5))
        assertEquals(listOf(1L), waiting)
    }

    @Test
    fun `nobody waits for answers once the engine has stopped`() {
        ask(Question.LeavePage(1, 7))
        questions.handle(EngineEvent.Stopped)
        assertEquals(emptyList<Long>(), waiting)
    }
}
