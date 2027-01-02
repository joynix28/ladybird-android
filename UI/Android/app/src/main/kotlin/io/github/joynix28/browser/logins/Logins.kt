// Copyright (c) 2027-present, joynix28.
// SPDX-License-Identifier: BSD-2-Clause

package io.github.joynix28.browser.logins

import io.github.joynix28.browser.data.Login
import io.github.joynix28.browser.data.LoginDao
import io.github.joynix28.browser.engine.EngineCommands
import io.github.joynix28.browser.engine.EngineEvent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Who the user is on sites: fills it in where a page asks for it, and keeps what the user signs in with.
 *
 * NB: The engine says of which origin a page is, which the page has no say in, and only fills in a page that still is of it.
 */
class Logins(
    private val dao: LoginDao,
    private val cipher: LoginCipher,
    private val commands: EngineCommands,
    private val scope: CoroutineScope,
    /** Whether the page of a view is one that the browser keeps nothing of. */
    private val isPrivate: (Long) -> Boolean,
    /** Whether the user lets the browser offer to keep who they are on a site. */
    private val offersToKeep: (origin: String) -> Boolean,
    private val background: CoroutineDispatcher = Dispatchers.Default,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** What the browser can fill in where the user is. */
    data class Offer(
        val viewId: Long,
        val origin: String,
        /** The autofill field name of the field that the user is in. */
        val field: String,
        val logins: List<Login>,
    ) {
        val isForNewPassword: Boolean
            get() = this.field == NEW_PASSWORD
    }

    /** What the user just signed in with, which the browser does not know yet. */
    data class Proposal(val origin: String, val userName: String, val password: String, val known: Login?) {
        /** NB: Passwords stay out of logs. */
        override fun toString() = "Proposal($origin, $userName)"
    }

    private val mutableOffer = MutableStateFlow<Offer?>(null)
    val offer: StateFlow<Offer?> = mutableOffer.asStateFlow()

    private val mutableProposal = MutableStateFlow<Proposal?>(null)
    val proposal: StateFlow<Proposal?> = mutableProposal.asStateFlow()

    /** Who the user said to be on the page before, on sites that ask for the password on a page of its own. */
    private val userNames = mutableMapOf<Long, Pair<String, String>>()
    private var withdrawal: Job? = null

    suspend fun handle(event: EngineEvent) {
        when (event) {
            is EngineEvent.AutofillFieldEntered -> offerFor(event)
            is EngineEvent.InputMethodChanged -> if (!event.state.isEnabled) withdrawSoon(event.viewId)
            is EngineEvent.AutofillFieldsSubmitted -> consider(event)
            is EngineEvent.TabClosed -> {
                userNames -= event.viewId
                mutableOffer.update { it?.takeUnless { offer -> offer.viewId == event.viewId } }
            }
            else -> {}
        }
    }

    private suspend fun offerFor(event: EngineEvent.AutofillFieldEntered) {
        withdrawal?.cancel()
        mutableOffer.value = when (event.field) {
            NEW_PASSWORD -> Offer(event.viewId, event.origin, event.field, emptyList())
            USER_NAME, EMAIL, TELEPHONE, CURRENT_PASSWORD ->
                Offer(event.viewId, event.origin, event.field, loginsFor(event.origin)).takeIf { it.logins.isNotEmpty() }
            else -> null
        }
    }

    /** The logins for a page, with those of its own origin before those of others of the site. */
    private suspend fun loginsFor(origin: String): List<Login> =
        dao.all().first().map { it to matchSites(it.origin, origin) }
            .filter { (_, match) -> match != SiteMatch.None }
            .sortedByDescending { (_, match) -> match }
            .map { (login, _) -> login }

    /** The user left the field, unless another one takes over at once. */
    private fun withdrawSoon(viewId: Long) {
        if (mutableOffer.value?.viewId != viewId) return
        withdrawal?.cancel()
        withdrawal = scope.launch {
            delay(WITHDRAWAL_DELAY_IN_MILLISECONDS)
            mutableOffer.value = null
        }
    }

    /** Takes note of what the user signs in with. */
    private suspend fun consider(event: EngineEvent.AutofillFieldsSubmitted) {
        if (isPrivate(event.viewId)) return
        val userName = listOf(USER_NAME, EMAIL, TELEPHONE).firstNotNullOfOrNull(event.fields::get)
        val password = event.fields[NEW_PASSWORD] ?: event.fields[CURRENT_PASSWORD]
        if (password == null) {
            if (userName != null) userNames[event.viewId] = event.origin to userName
            return
        }
        val userNameBefore = userNames.remove(event.viewId)
            ?.takeIf { (origin, _) -> matchSites(origin, event.origin) != SiteMatch.None }?.second
        propose(event.origin, userName ?: userNameBefore.orEmpty(), password)
    }

    private suspend fun propose(origin: String, userName: String, password: String) {
        val known = loginsFor(origin).filter { it.userName == userName || userName.isEmpty() }
        val same = known.find { passwordOf(it) == password }
        if (same != null) {
            dao.setLastUsed(same.id, now())
            return
        }
        if (!offersToKeep(origin)) return
        val changed = known.firstOrNull()
        mutableProposal.value = Proposal(origin, userName.ifEmpty { changed?.userName.orEmpty() }, password, changed)
    }

    fun withdrawProposal() {
        mutableProposal.value = null
    }

    /** Keeps what the user signed in with, in the place of what the browser had for it. */
    suspend fun keep(proposal: Proposal) {
        mutableProposal.value = null
        keep(proposal.known?.origin ?: proposal.origin, proposal.userName, proposal.password, proposal.known)
    }

    suspend fun keep(origin: String, userName: String, password: String, previous: Login? = null) {
        val time = now()
        val sealed = withContext(background) { cipher.seal(password, ownerOf(origin, userName)) }
        if (previous != null && (previous.origin != origin || previous.userName != userName)) dao.remove(previous.id)
        dao.put(Login(origin = origin, userName = userName, sealedPassword = sealed, createdAt = previous?.createdAt ?: time, lastUsed = time))
    }

    suspend fun remove(login: Login) = dao.remove(login.id)

    /** Puts back what was just removed. */
    suspend fun restore(login: Login) {
        dao.put(login)
    }

    suspend fun passwordOf(login: Login): String? =
        withContext(background) { cipher.open(login.sealedPassword, ownerOf(login.origin, login.userName)) }

    /** Fills in the page that the offer is for. The caller made sure that it is the user who asks. */
    suspend fun fillIn(offer: Offer, login: Login) {
        val password = passwordOf(login) ?: return
        mutableOffer.value = null
        val fields = listOf(USER_NAME, EMAIL, TELEPHONE).associateWith { login.userName }.filterValues(String::isNotEmpty)
        commands.fillInFields(offer.viewId, offer.origin, fields + (CURRENT_PASSWORD to password))
        dao.setLastUsed(login.id, now())
    }

    /** Fills in a password that the browser made. It offers to keep it once the user submits it. */
    fun fillInNewPassword(offer: Offer, password: String) {
        mutableOffer.value = null
        commands.fillInFields(offer.viewId, offer.origin, mapOf(NEW_PASSWORD to password))
    }

    fun withdrawOffer() {
        mutableOffer.value = null
    }

    /** Adds the logins of another browser. Returns how many there were that are new, or that have another password. */
    suspend fun import(entries: List<LoginFile.Entry>): Int = entries.count { entry ->
        val known = dao.find(entry.origin, entry.userName)
        if (known != null && passwordOf(known) == entry.password) return@count false
        keep(entry.origin, entry.userName, entry.password, known)
        true
    }

    /** The logins with their passwords, without those that cannot be read any more. */
    suspend fun open(logins: List<Login>): List<OpenLogin> = logins.mapNotNull { login -> passwordOf(login)?.let { OpenLogin(login, it) } }

    suspend fun export(): List<LoginFile.Entry> = dao.all().first().mapNotNull { login ->
        passwordOf(login)?.let { LoginFile.Entry(login.origin, login.userName, it) }
    }

    companion object {
        const val USER_NAME = "username"
        const val EMAIL = "email"
        const val TELEPHONE = "tel"
        const val CURRENT_PASSWORD = "current-password"
        const val NEW_PASSWORD = "new-password"
        private const val WITHDRAWAL_DELAY_IN_MILLISECONDS = 250L

        private fun ownerOf(origin: String, userName: String) = "$origin\n$userName"
    }
}
