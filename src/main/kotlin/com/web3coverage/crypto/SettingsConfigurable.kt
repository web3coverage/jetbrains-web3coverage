package com.web3coverage.crypto

import com.intellij.openapi.options.Configurable
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import javax.swing.JComponent
import javax.swing.JPanel

class SettingsConfigurable : Configurable {
    private var symbolField: JBTextField? = null
    private var languageBox: ComboBox<String>? = null

    override fun getDisplayName(): String = "web3coverage"

    override fun createComponent(): JComponent {
        val symbol = JBTextField(10)
        val language = ComboBox(arrayOf("en", "ru"))
        symbolField = symbol
        languageBox = language
        val form = FormBuilder.createFormBuilder()
            .addLabeledComponent("Coin in the status bar:", symbol)
            .addLabeledComponent("News language:", language)
            .addComponentFillVertically(JPanel(), 0)
            .panel
        reset()
        return form
    }

    override fun isModified(): Boolean {
        val settings = Settings.get()
        return Settings.normalize(symbolField?.text) != settings.symbol ||
            (languageBox?.selectedItem as? String ?: "en") != settings.newsLanguage
    }

    override fun apply() {
        val settings = Settings.get()
        settings.symbol = symbolField?.text ?: "BTC"
        settings.newsLanguage = languageBox?.selectedItem as? String ?: "en"
        symbolField?.text = settings.symbol
        PriceService.get().refresh(force = true)
    }

    override fun reset() {
        val settings = Settings.get()
        symbolField?.text = settings.symbol
        languageBox?.selectedItem = settings.newsLanguage
    }

    override fun disposeUIResources() {
        symbolField = null
        languageBox = null
    }
}
