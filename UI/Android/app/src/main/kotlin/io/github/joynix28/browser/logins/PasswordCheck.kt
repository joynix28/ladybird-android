// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import io.github.joynix28.browser.data.Login
import io.github.joynix28.browser.pages.PageAddress
import kotlin.math.abs
import kotlin.math.log2

/** What speaks against a password, the worst first. */
enum class PasswordFlaw { Leaked, Reused, Weak }

/** A password with who the user is on the site. */
data class OpenLogin(val login: Login, val password: String) {
    /** NB: Passwords stay out of logs. */
    override fun toString() = "OpenLogin(${login.origin}, ${login.userName})"
}

/** Looks for passwords that someone else could find out. */
object PasswordCheck {
    /** With fewer bits than that, a computer that got hold of what a site keeps finds the password in no time. */
    private const val ENOUGH_BITS = 45.0

    /** What a character counts that follows from the one before it. */
    private const val EXPECTED = 0.25

    private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm", "azertyuiop", "qsdfghjklm", "wxcvbn", "qwertzuiop", "yxcvbnm")

    /** What people take most, of those that are words. */
    private val words = listOf(
        "password", "passwort", "motdepasse", "bonjour", "welcome", "admin", "letmein", "iloveyou", "jetaime", "soleil", "sunshine", "princess",
        "doudou", "loulou", "chouchou", "nicolas", "marseille", "football", "baseball", "dragon", "monkey", "master", "shadow", "superman", "batman",
        "pokemon", "starwars", "chocolat", "secret", "user", "login", "test",
    )

    /** About how many bits there are to guess, for someone who knows the site and the name of the user. */
    fun bitsOf(password: String, known: List<String> = emptyList()): Double {
        val lower = password.lowercase()
        val isPartOfWord = BooleanArray(password.length)
        for (word in words + known.map(String::lowercase).filter { it.length > 3 }) {
            var start = lower.indexOf(word)
            while (start >= 0) {
                // The first character stands for which word it is.
                for (index in start + 1 until start + word.length) isPartOfWord[index] = true
                start = lower.indexOf(word, start + 1)
            }
        }
        val length = password.indices.sumOf { index -> if (isPartOfWord[index] || index > 0 && follows(lower[index - 1], lower[index])) EXPECTED else 1.0 }
        val alphabet = (if (password.any(Char::isLowerCase)) 26 else 0) + (if (password.any(Char::isUpperCase)) 26 else 0) +
            (if (password.any(Char::isDigit)) 10 else 0) + (if (password.any { !it.isLetterOrDigit() }) 32 else 0)
        return length * log2(alphabet.coerceAtLeast(2).toDouble())
    }

    private fun follows(previous: Char, next: Char): Boolean =
        abs(next - previous) <= 1 || rows.any { row -> row.indexOf(previous).let { it >= 0 && abs(it - row.indexOf(next)) == 1 && next in row } }

    fun isWeak(login: Login, password: String): Boolean =
        bitsOf(password, listOf(PageAddress(login.origin).site.substringBefore('.'), login.userName.substringBefore('@'))) < ENOUGH_BITS

    /** What speaks against each of the passwords. Those that nothing speaks against are left out. */
    fun flawsOf(logins: List<OpenLogin>, leaked: Set<String> = emptySet()): Map<OpenLogin, Set<PasswordFlaw>> {
        val reused = logins.groupBy(OpenLogin::password).filterValues { same ->
            same.any { matchSites(it.login.origin, same.first().login.origin) == SiteMatch.None }
        }.keys
        return logins.associateWith { open ->
            buildSet {
                if (open.password in leaked) add(PasswordFlaw.Leaked)
                if (open.password in reused) add(PasswordFlaw.Reused)
                if (isWeak(open.login, open.password)) add(PasswordFlaw.Weak)
            }
        }.filterValues(Set<PasswordFlaw>::isNotEmpty)
    }
}
