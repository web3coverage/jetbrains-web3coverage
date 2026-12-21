package com.web3coverage.crypto

import com.google.gson.JsonObject
import com.intellij.icons.AllIcons
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.SimpleToolWindowPanel
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.ScrollPaneFactory
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTabbedPane
import com.intellij.ui.content.ContentFactory
import com.intellij.ui.table.JBTable
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.swing.JPanel
import javax.swing.ListSelectionModel
import javax.swing.table.DefaultTableModel

class PanelFactory : ToolWindowFactory, DumbAware {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = Panel(project)
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        toolWindow.contentManager.addContent(content)
        panel.reload(false)
    }
}

/** One table of rows with a link to open on double click. */
class Rows(val columns: List<String>, val rows: List<List<String>>, val links: List<String>, val footer: String)

class Panel(private val project: Project) : SimpleToolWindowPanel(true, true) {
    private class Tab(val title: String, val load: (Boolean) -> Rows) {
        val model = object : DefaultTableModel() {
            override fun isCellEditable(row: Int, column: Int): Boolean = false
        }
        val table = JBTable(model)
        val status = JBLabel(" ")
        var links: List<String> = emptyList()
    }

    private val tabs = listOf(
        Tab("Prices") { Data.prices(it) },
        Tab("News") { Data.news(it) },
        Tab("Market") { Data.market(it) },
        Tab("Unlocks") { Data.unlocks(it) },
    )

    init {
        val pane = JBTabbedPane()
        for (tab in tabs) {
            tab.table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
            tab.table.setShowGrid(false)
            tab.table.emptyText.text = "Loading…"
            tab.table.addMouseListener(object : MouseAdapter() {
                override fun mouseClicked(e: MouseEvent) {
                    if (e.clickCount != 2) return
                    val row = tab.table.rowAtPoint(e.point)
                    if (row < 0) return
                    val link = tab.links.getOrNull(tab.table.convertRowIndexToModel(row)).orEmpty()
                    if (link.isNotEmpty()) BrowserUtil.browse(link)
                }
            })
            tab.status.border = JBUI.Borders.empty(4, 8)
            val holder = JPanel(BorderLayout())
            holder.add(ScrollPaneFactory.createScrollPane(tab.table, true), BorderLayout.CENTER)
            holder.add(tab.status, BorderLayout.SOUTH)
            pane.addTab(tab.title, holder)
        }
        setContent(pane)

        val refresh = object : DumbAwareAction("Refresh", "Load fresh data from web3coverage", AllIcons.Actions.Refresh) {
            override fun actionPerformed(e: AnActionEvent) = reload(true)
            override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT
        }
        val site = object : DumbAwareAction("Open web3coverage", "Open web3coverage.com in the browser", AllIcons.General.Web) {
            override fun actionPerformed(e: AnActionEvent) =
                BrowserUtil.browse(Api.tag("https://web3coverage.com/en/", "panel"))
            override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT
        }
        val toolbar = ActionManager.getInstance()
            .createActionToolbar("web3coverage.toolbar", DefaultActionGroup(refresh, site), true)
        toolbar.targetComponent = this
        setToolbar(toolbar.component)
    }

    fun reload(force: Boolean) {
        if (force) PriceService.get().refresh(true)
        for (tab in tabs) {
            AppExecutorUtil.getAppExecutorService().execute {
                val result = runCatching { tab.load(force) }
                ApplicationManager.getApplication().invokeLater {
                    if (project.isDisposed) return@invokeLater
                    result.onSuccess { show(tab, it) }.onFailure { fail(tab, it.message ?: "No data.") }
                }
            }
        }
    }

    private fun show(tab: Tab, rows: Rows) {
        tab.links = rows.links
        tab.model.setDataVector(rows.rows.map { it.toTypedArray<Any>() }.toTypedArray(), rows.columns.toTypedArray<Any>())
        tab.table.emptyText.text = "Nothing to show right now."
        tab.status.text = rows.footer.ifEmpty { " " }
    }

    private fun fail(tab: Tab, message: String) {
        if (tab.model.rowCount == 0) tab.table.emptyText.text = message
        tab.status.text = message
    }
}

object Data {
    private val day = DateTimeFormatter.ofPattern("MMM d", Locale.US).withZone(ZoneId.systemDefault())
    private val time = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US).withZone(ZoneId.systemDefault())

    private fun at(iso: String, format: DateTimeFormatter): String =
        runCatching { format.format(Instant.parse(iso)) }.getOrDefault("")

    private fun updated(data: JsonObject): String {
        val t = at(data.str("updated_utc"), time)
        return if (t.isEmpty()) "Double-click a row to open it on web3coverage." else "Updated $t. Double-click a row to open it on web3coverage."
    }

    fun prices(force: Boolean): Rows {
        val args = JsonObject()
        args.addProperty("limit", 50)
        val data = Api.callTool("get_crypto_prices", args, force)
        val coins = data.list("coins")
        return Rows(
            listOf("Coin", "Price", "1h", "24h", "7d", "Market cap"),
            coins.map {
                listOf(
                    "${it.str("symbol")}  ${it.str("name")}", Api.usd(it.num("price_usd")), Api.pct(it.num("change_1h_pct")),
                    Api.pct(it.num("change_24h_pct")), Api.pct(it.num("change_7d_pct")), Api.usd(it.num("market_cap_usd")),
                )
            },
            coins.map { Api.tag(it.str("url"), "prices") },
            updated(data),
        )
    }

    fun news(force: Boolean): Rows {
        val args = JsonObject()
        args.addProperty("lang", Settings.get().newsLanguage)
        args.addProperty("limit", 30)
        val data = Api.callTool("get_crypto_news", args, force)
        val items = data.list("items")
        return Rows(
            listOf("Headline", "Outlet", "Published"),
            items.map { listOf(it.str("headline"), it.str("outlet"), at(it.str("published_utc"), time)) },
            items.map { Api.tag(it.str("summary_url"), "news") },
            updated(data),
        )
    }

    fun market(force: Boolean): Rows {
        val data = Api.callTool("get_market_overview", JsonObject(), force)
        val page = Api.tag(data.str("page"), "market")
        val rows = mutableListOf<List<String>>()
        val links = mutableListOf<String>()
        fun add(name: String, value: String, link: String = page) {
            if (value.isEmpty()) return
            rows.add(listOf(name, value))
            links.add(link)
        }
        add("Total market cap", Api.usd(data.num("total_market_cap_usd")))
        add("Volume 24h", Api.usd(data.num("volume_24h_usd")))
        add("BTC dominance", data.num("btc_dominance_pct")?.let { String.format(Locale.US, "%.2f%%", it) }.orEmpty())
        add("ETH dominance", data.num("eth_dominance_pct")?.let { String.format(Locale.US, "%.2f%%", it) }.orEmpty())
        data.num("fear_greed_index")?.toInt()?.let {
            add("Fear and Greed index", "$it, ${Api.fearGreedZone(it)}", Api.tag("https://web3coverage.com/en/fear-greed", "market"))
        }
        for (coin in data.list("top_gainers_24h").take(5)) {
            add("Gainer: ${coin.str("symbol")}", "${Api.usd(coin.num("price_usd"))}  ${Api.pct(coin.num("change_24h_pct"))}", Api.tag(coin.str("url"), "market"))
        }
        for (coin in data.list("top_losers_24h").take(5)) {
            add("Loser: ${coin.str("symbol")}", "${Api.usd(coin.num("price_usd"))}  ${Api.pct(coin.num("change_24h_pct"))}", Api.tag(coin.str("url"), "market"))
        }
        return Rows(listOf("Metric", "Value"), rows, links, updated(data))
    }

    fun unlocks(force: Boolean): Rows {
        val args = JsonObject()
        args.addProperty("days", 30)
        args.addProperty("limit", 30)
        val data = Api.callTool("get_token_unlocks", args, force)
        val page = Api.tag(data.str("page"), "unlocks")
        val items = data.list("unlocks")
        return Rows(
            listOf("Date", "Token", "Value", "Of supply"),
            items.map {
                listOf(
                    at(it.str("date_utc"), day), "${it.str("symbol")}  ${it.str("token")}", Api.usd(it.num("value_usd")),
                    it.num("pct_of_supply")?.let { p -> String.format(Locale.US, "%.2f%%", p) }.orEmpty(),
                )
            },
            items.map { page },
            "Next 30 days. Double-click a row to open the unlocks calendar on web3coverage.",
        )
    }
}
