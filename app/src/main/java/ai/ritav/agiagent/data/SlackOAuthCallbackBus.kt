package ai.ritav.agiagent.data

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/** Bounded in-memory callback relay. PKCE state validation occurs in the UI consumer. */
object SlackOAuthCallbackBus {
    private val channel = Channel<String>(1, BufferOverflow.DROP_OLDEST)
    val callbackUris = channel.receiveAsFlow()

    fun publish(rawUri: String?) {
        if (rawUri.isNullOrBlank() || rawUri.length > 8192) return
        if (!rawUri.startsWith("${SlackOAuthClient.REDIRECT_URI}?")) return
        channel.trySend(rawUri)
    }
}
