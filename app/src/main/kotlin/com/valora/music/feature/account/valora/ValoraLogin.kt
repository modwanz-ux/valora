package com.valora.music.feature.account.valora

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import com.valora.music.AppGraph
import com.valora.music.R
import com.valora.music.core.seal.Sealed
import com.valora.music.feature.account.Connectivity
import com.valora.music.feature.social.SocialIdentity
import com.valora.music.graph
import com.valora.music.ui.components.Toasts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "Masuk dengan Google" (AKUN-VALORA.md sections 2 and 3). Only the browser sign-in is used: the app opens
 * `https://srv.valora.id/v1/auth/google/start` in a Custom Tab with a random state and a PKCE challenge, the server
 * signs in with Google (its own Web client), and sends the browser to `valora://auth/done?code=..&state=..`;
 * [AuthDoneActivity] hands that here, the state is checked and the code is exchanged at `POST /v1/auth/handoff` with
 * the verifier (kept in memory and in `files/account/pending.json`, so it works after the process died meanwhile).
 * Credential Manager is not used: its Google ID option is not under a licence the app allows (and Google Play
 * services libraries are never added).
 */
internal object ValoraLogin {
    private const val TAG = "ValoraAccount"

    sealed interface State {
        data object Idle : State

        /** The browser is open; [left] = the app went to the background since. */
        data class Waiting(val since: Long, val left: Boolean = false) : State

        data object Working : State

        /**
         * Signed in (the restore may follow). [seq] tells a new sign-in from an old one; [origin] = where it was started
         * (the welcome and the gate go on by themselves; any other sign-in asks for the username right after).
         */
        data class Done(val seq: Int, val origin: Origin = Origin.OTHER) : State
    }

    /** Where a sign-in was started (SATU-AKUN.md 3.1 and 3.2). A sign-in that ends in a new process counts as [OTHER]. */
    enum class Origin { WELCOME, GATE, OTHER }

    @Volatile private var origin = Origin.OTHER

    /**
     * The build has a Google Web client id (sealed, docs/spec/SEAL.md) and the vault opens: the sign-in exists. An empty
     * id, or a copy of the app that is not recognised, hides every "Masuk dengan Google".
     */
    val enabled: Boolean get() = false

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    private val _unavailable = MutableStateFlow(false)

    /** The server said its Google sign-in is not set up yet (`not_configured`): the buttons stay off until the next start. */
    val unavailable: StateFlow<Boolean> = _unavailable

    @Volatile private var pending: PendingLogin? = null

    @Volatile private var seq = 0

    /**
     * The colours of the sign-in sheet's bar, taken from the app's page so the sheet looks like part of the app (the
     * browser follows [dark] for its own parts and, where the site supports it, Google's page too).
     */
    class TabLook(val bar: Int, val dark: Boolean)

    /** Opens the sign-in in a Custom Tab; [from] = where it was started. */
    fun start(activity: Activity, look: TabLook? = null, from: Origin = Origin.OTHER) {
        return
    }

    private fun notConfigured(graph: AppGraph) {
        _unavailable.value = true
        fail(graph, R.string.account_valora_unavailable)
    }

    private fun fail(graph: AppGraph, message: Int?) {
        pending = null
        _state.value = State.Idle
        graph.scope.launch(Dispatchers.Main) { LoginTab.idle() }
        graph.scope.launch { AccountStore.dropPending(graph.app) }
        if (message != null) Toasts.show(graph.app.getString(message), failure = true)
    }

    /** The browser opened over the app (the main screen was paused or stopped under the sign-in page). */
    fun onAppLeft() {
        val s = _state.value
        if (s is State.Waiting && !s.left) _state.value = s.copy(left = true)
    }

    /**
     * The app is in front again. When the browser was closed without an answer (Back, or the user stopped), the
     * sign-in is given up quietly a moment later (an answer arrives before the app resumes, so it is never cut off;
     * 400 ms, was 1.2 s: the button said "Menunggu Google…" too long after the page was closed).
     */
    fun onAppBack(graph: AppGraph) {
        val s = _state.value
        if (s !is State.Waiting || !s.left) return
        graph.scope.launch {
            delay(400)
            val now = _state.value
            if (now is State.Waiting && now.since == s.since) fail(graph, null)
        }
    }

    /**
     * The link from the browser (`valora://auth/done?...`), from [AuthDoneActivity]. The state of the link is compared
     * with the waiting sign-in's FIRST ([AuthCodes.judge]): a link that is not its answer changes nothing, so a web page
     * or another app cannot abort a sign-in, and an `error` link cannot switch the Google buttons off (SEC-06).
     */
    fun onRedirect(context: Context, uri: String?) {
        val graph = context.graph
        val r = AuthCodes.parseRedirect(uri)
        if (r == AuthCodes.Redirect.NotOurs) return
        graph.scope.launch {
            try {
                val inMemory = pending
                // a sign-in started in another process (the weak phone ended the app meanwhile) counts as "other"
                val p = inMemory ?: AccountStore.peekPending(graph.app)
                when (val v = AuthCodes.judge(r, p?.state, p?.at, System.currentTimeMillis())) {
                    AuthCodes.Verdict.Ignore -> Log.w(TAG, "sign-in link that is not the answer of the started sign-in ignored")
                    AuthCodes.Verdict.Expired -> {
                        consume(graph)
                        fail(graph, R.string.account_valora_sign_in_expired)
                    }
                    is AuthCodes.Verdict.Stopped -> {
                        consume(graph)
                        // the user stopped at Google's page (access_denied), or the server could not sign in (failed): no
                        // toast for a plain stop. `not_configured` only says so here; it never switches the buttons off
                        // (only the server's own answer to the handoff does, below).
                        fail(
                            graph,
                            when (v.error) {
                                "access_denied", "cancelled" -> null
                                "not_configured" -> R.string.account_valora_unavailable
                                else -> R.string.account_valora_sign_in_failed
                            },
                        )
                    }
                    is AuthCodes.Verdict.Proceed -> {
                        val verifier = p?.verifier ?: return@launch
                        val from = if (inMemory != null) origin else Origin.OTHER
                        consume(graph)
                        _state.value = State.Working
                        finish(graph, v.code, verifier, from)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AccountException) {
                if (e.problem == AccountProblem.NOT_CONFIGURED) notConfigured(graph) else fail(graph, AccountMessages.signIn(e.problem))
            } catch (e: Exception) {
                Log.w(TAG, "sign-in failed: ${e.javaClass.simpleName}")
                fail(graph, R.string.account_valora_sign_in_failed)
            }
        }
    }

    /** The waiting sign-in is used up: its answer is being handled (a code is used once). */
    private suspend fun consume(graph: AppGraph) {
        pending = null
        AccountStore.dropPending(graph.app)
    }

    /**
     * The handoff; the answer's token is always stored (the server sends back the same token when it only linked this
     * device's anonymous identity, a new one otherwise).
     */
    private suspend fun finish(graph: AppGraph, code: String, verifier: String, from: Origin) {
        val label = AuthCodes.deviceLabel(Build.MANUFACTURER, Build.MODEL)
        val before = SocialIdentity.current(graph.app)
        // the display name is the Google name by default (server 0.3.2 names every new account after Google)
        val answer = AccountApi.handoff(graph, code, verifier, label)
        if (!answer.user.google) throw AccountException(AccountProblem.BROKEN)
        val name = answer.user.name.ifBlank { before?.name.orEmpty() }
        SocialIdentity.adopt(
            graph.app,
            answer.user.id,
            name,
            answer.token,
            answer.user.createdAt.takeIf { it > 0 } ?: System.currentTimeMillis(),
            username = answer.user.username,
            role = answer.user.role,
            avatar = answer.user.avatar,
        )
        // from here on the phone counts as signed in: whoever goes on afterwards waits for the restore's check first
        CloudRestoreFlow.expect()
        val old = AccountStore.load(graph.app)
        // the same account again keeps its backup state; another one starts fresh
        val keep = old?.takeIf { it.userId == answer.user.id }
        AccountStore.save(
            graph.app,
            (keep ?: AccountState(userId = answer.user.id)).copy(
                name = name,
                email = answer.email ?: keep?.email,
                picture = answer.picture ?: keep?.picture,
                signedInAt = System.currentTimeMillis(),
                decided = false,
            ),
        )
        // the restore check starts before "done", so whoever goes on after the sign-in can wait until it has ended
        CloudRestoreFlow.afterSignIn(graph)
        seq++
        _state.value = State.Done(seq, from)
        withContext(Dispatchers.Main) { LoginTab.idle() }
        Toasts.show(answer.email?.let { graph.app.getString(R.string.account_valora_signed_in_as, it) } ?: graph.app.getString(R.string.account_valora_signed_in))
        CloudBackup.poke(graph)
    }
}
