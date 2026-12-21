package com.web3coverage.crypto

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

@Service(Service.Level.APP)
@State(name = "Web3coverageSettings", storages = [Storage("web3coverage.xml")])
class Settings : PersistentStateComponent<Settings.State> {
    class State {
        var symbol: String = "BTC"
        var newsLanguage: String = "en"
    }

    private var state = State()

    override fun getState(): State = state

    override fun loadState(state: State) {
        this.state = state
    }

    var symbol: String
        get() = normalize(state.symbol)
        set(value) {
            state.symbol = normalize(value)
        }

    var newsLanguage: String
        get() = if (state.newsLanguage == "ru") "ru" else "en"
        set(value) {
            state.newsLanguage = if (value == "ru") "ru" else "en"
        }

    companion object {
        fun get(): Settings = ApplicationManager.getApplication().getService(Settings::class.java)

        fun normalize(raw: String?): String {
            val s = (raw ?: "").trim().uppercase().filter { it.isLetterOrDigit() }.take(12)
            return s.ifEmpty { "BTC" }
        }
    }
}
