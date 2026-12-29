package com.qutbi.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qutbi.app.data.AiChange
import com.qutbi.app.data.AiError
import com.qutbi.app.data.AiSettings
import com.qutbi.app.data.Prefs
import com.qutbi.app.data.aiChange
import com.qutbi.app.data.askServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

const val AI_PENDING = 0
const val AI_DONE = 1
const val AI_CANCELLED = 2
const val AI_FAILED = 3

private const val AI_MEMORY = 30

class AiProposal(val change: AiChange) {
    var status by mutableStateOf(AI_PENDING)
}

class AiMessage(val id: Long, val text: String, val mine: Boolean, val proposals: List<AiProposal> = emptyList())

/** The conversation lives in memory only, is limited in length and ends with the app. */
class AiViewModel(application: Application) : AndroidViewModel(application) {
    val settings = AiSettings(application)
    val messages = mutableStateListOf<AiMessage>()

    var busy by mutableStateOf(false)
        private set

    /** A page the assistant asked to open; the screen clears it once used. */
    var page by mutableStateOf<String?>(null)

    private var state: JSONObject? = null
    private var next = 0L
    private var request: Job? = null

    val pending: List<AiProposal>
        get() = messages.lastOrNull { !it.mine }?.proposals?.filter { it.status == AI_PENDING } ?: emptyList()

    fun addMine(text: String) = add(AiMessage(++next, text, true))

    fun addBot(text: String) = add(AiMessage(++next, text, false))

    fun clear() {
        request?.cancel()
        busy = false
        state = null
        messages.clear()
    }

    fun send(text: String, context: JSONObject) {
        if (busy) return
        // Older proposals expire, so an old card cannot be confirmed by mistake.
        messages.forEach { message ->
            message.proposals.forEach { if (it.status == AI_PENDING) it.status = AI_CANCELLED }
        }
        addMine(text)
        busy = true
        request = viewModelScope.launch {
            try {
                val reply = withContext(Dispatchers.IO) { askServer(settings, text, context, state) }
                state = reply.state
                val proposals = reply.actions.mapNotNull { aiChange(it) }.map { AiProposal(it) }
                add(AiMessage(++next, reply.text, false, proposals))
                page = reply.open
            } catch (e: AiError) {
                val words = Prefs.localized(getApplication<Application>())
                addBot(
                    when (e.code) {
                        0 -> words.getString(R.string.ai_offline)
                        401 -> words.getString(R.string.ai_bad_key)
                        else -> words.getString(R.string.ai_server_error, e.code)
                    }
                )
            } finally {
                busy = false
            }
        }
    }

    private fun add(message: AiMessage) {
        messages.add(message)
        while (messages.size > AI_MEMORY) messages.removeAt(0)
    }
}
