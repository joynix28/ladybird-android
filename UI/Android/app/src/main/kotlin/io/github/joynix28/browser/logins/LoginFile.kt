// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import io.github.joynix28.browser.pages.PageAddress

/** Passwords in a table of text, as Chrome, Firefox, Safari and the managers of passwords write and read them. */
object LoginFile {
    data class Entry(val origin: String, val userName: String, val password: String) {
        /** NB: Passwords stay out of logs. */
        override fun toString() = "Entry($origin, $userName)"
    }

    private val addressColumns = listOf("url", "login_uri", "website", "web site", "uri", "site")
    private val userNameColumns = listOf("username", "login_username", "user name", "login", "user", "email")
    private val passwordColumns = listOf("password", "login_password")

    /** The entries of a table, whose first line names the columns. Lines without an address or a password are left out. */
    fun parse(text: String): List<Entry> {
        val rows = parseRows(text.removePrefix("\uFEFF"))
        val header = rows.firstOrNull()?.map { it.trim().lowercase() } ?: return emptyList()

        fun columnOf(names: List<String>) = names.firstNotNullOfOrNull { name -> header.indexOf(name).takeIf { it >= 0 } }

        val address = columnOf(addressColumns) ?: return emptyList()
        val password = columnOf(passwordColumns) ?: return emptyList()
        val userName = columnOf(userNameColumns)
        return rows.drop(1).mapNotNull { row ->
            val origin = row.getOrNull(address)?.let(::originOf) ?: return@mapNotNull null
            val secret = row.getOrNull(password).orEmpty().ifEmpty { return@mapNotNull null }
            Entry(origin, userName?.let(row::getOrNull).orEmpty(), secret)
        }.distinctBy { it.origin to it.userName }
    }

    fun write(entries: List<Entry>): String = buildString {
        append("name,url,username,password\n")
        for (entry in entries) {
            val fields = listOf(PageAddress(entry.origin).host.orEmpty(), entry.origin, entry.userName, entry.password)
            append(fields.joinToString(",", transform = ::quote)).append('\n')
        }
    }

    /** The origin that an address is of, which is one of the web. An address without a scheme is a secure one. */
    internal fun originOf(address: String): String? {
        val text = address.trim()
        val parsed = PageAddress(if ("://" in text) text else "https://$text")
        val host = parsed.host?.lowercase() ?: return null
        val usualPort = when (parsed.scheme) {
            "https" -> HTTPS_PORT
            "http" -> HTTP_PORT
            else -> return null
        }
        return if (parsed.port == usualPort) "${parsed.scheme}://$host" else "${parsed.scheme}://$host:${parsed.port}"
    }

    private const val HTTP_PORT = 80
    private const val HTTPS_PORT = 443

    private fun quote(text: String): String =
        if (text.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"${text.replace("\"", "\"\"")}\"" else text

    private fun parseRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var isQuoted = false
        var index = 0

        fun endField() {
            row += field.toString()
            field.clear()
        }

        fun endRow() {
            endField()
            if (row.any(String::isNotEmpty)) rows += row
            row = mutableListOf()
        }

        while (index < text.length) {
            val character = text[index++]
            when {
                isQuoted && character == '"' && text.getOrNull(index) == '"' -> {
                    field.append('"')
                    index++
                }
                character == '"' && (isQuoted || field.isEmpty()) -> isQuoted = !isQuoted
                isQuoted -> field.append(character)
                character == ',' -> endField()
                character == '\n' -> endRow()
                character != '\r' -> field.append(character)
            }
        }
        endRow()
        return rows
    }
}
