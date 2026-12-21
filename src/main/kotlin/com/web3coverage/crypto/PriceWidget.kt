package com.web3coverage.crypto

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.StatusBar
import com.intellij.openapi.wm.StatusBarWidget
import com.intellij.openapi.wm.StatusBarWidgetFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.util.Consumer
import java.awt.Component
import java.awt.event.MouseEvent

class PriceWidgetFactory : StatusBarWidgetFactory {
    override fun getId(): String = PriceWidget.ID

    override fun getDisplayName(): String = "web3coverage Price"

    override fun isAvailable(project: Project): Boolean = true

    override fun createWidget(project: Project): StatusBarWidget = PriceWidget(project)

    override fun canBeEnabledOn(statusBar: StatusBar): Boolean = true
}

class PriceWidget(private val project: Project) : StatusBarWidget, StatusBarWidget.TextPresentation {
    private var statusBar: StatusBar? = null

    override fun ID(): String = ID

    override fun install(statusBar: StatusBar) {
        this.statusBar = statusBar
        val service = PriceService.get()
        ApplicationManager.getApplication().messageBus.connect(this)
            .subscribe(PriceService.TOPIC, PriceService.Listener {
                ApplicationManager.getApplication().invokeLater {
                    if (!project.isDisposed) this.statusBar?.updateWidget(ID)
                }
            })
        service.start()
    }

    override fun getPresentation(): StatusBarWidget.WidgetPresentation = this

    override fun getText(): String = text(PriceService.get().quote)

    override fun getAlignment(): Float = Component.CENTER_ALIGNMENT

    override fun getTooltipText(): String {
        val quote = PriceService.get().quote
        val base = "${quote.symbol} price and 24h change from web3coverage. Click to open the panel."
        return if (quote.error != null) "${quote.error} $base" else base
    }

    override fun getClickConsumer(): Consumer<MouseEvent> = Consumer {
        val window = ToolWindowManager.getInstance(project).getToolWindow(TOOL_WINDOW_ID)
        if (window != null) window.activate(null)
        else PriceService.get().quote.url.takeIf { it.isNotEmpty() }?.let { BrowserUtil.browse(it) }
    }

    override fun dispose() {
        statusBar = null
    }

    companion object {
        const val ID = "web3coverage.price"
        const val TOOL_WINDOW_ID = "web3coverage"

        fun text(quote: PriceService.Quote): String {
            val price = quote.price ?: return "${quote.symbol} …"
            val change = Api.pct(quote.change24h)
            return if (change.isEmpty()) "${quote.symbol} ${Api.usd(price)}" else "${quote.symbol} ${Api.usd(price)} $change"
        }
    }
}
