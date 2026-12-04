package ai.ritav.agiagent.data

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/** Bounded in-memory relay; GitLab PKCE state validation happens in the consent UI. */
object GitLabOAuthCallbackBus {
    private val channel = Channel<String>(1, BufferOverflow.DROP_OLDEST)
    val callbackUris = channel.receiveAsFlow()

    fun publish(rawUri: String?) {
        if (rawUri.isNullOrBlank() || rawUri.length > 8192) return
        if (!rawUri.startsWith("${GitLabOAuthClient.REDIRECT_URI}?")) return
        channel.trySend(rawUri)
    }
}
