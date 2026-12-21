package com.web3coverage.crypto

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.util.concurrency.AppExecutorUtil
import com.intellij.util.messages.Topic
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** Keeps the status bar price fresh. One background poll for the whole IDE. */
@Service(Service.Level.APP)
class PriceService : Disposable {
    data class Quote(val symbol: String, val price: Double?, val change24h: Double?, val url: String, val error: String?)

    fun interface Listener {
        fun quoteChanged(quote: Quote)
    }

    @Volatile
    var quote: Quote = Quote(Settings.get().symbol, null, null, "", null)
        private set

    private var task: ScheduledFuture<*>? = null

    @Synchronized
    fun start() {
        if (task != null) return
        task = AppExecutorUtil.getAppScheduledExecutorService()
            .scheduleWithFixedDelay({ load(false) }, 0, 120, TimeUnit.SECONDS)
    }

    fun refresh(force: Boolean) {
        AppExecutorUtil.getAppExecutorService().execute { load(force) }
    }

    private fun load(force: Boolean) {
        val symbol = Settings.get().symbol
        val next = try {
            val args = JsonObject()
            val symbols = JsonArray()
            symbols.add(symbol)
            args.add("symbols", symbols)
            val coin = Api.callTool("get_crypto_prices", args, force).list("coins")
                .firstOrNull { it.str("symbol").equals(symbol, ignoreCase = true) }
            if (coin == null) Quote(symbol, null, null, "", "$symbol is not in the top 100 coins.")
            else Quote(symbol, coin.num("price_usd"), coin.num("change_24h_pct"), Api.tag(coin.str("url"), "statusbar"), null)
        } catch (e: Exception) {
            Quote(symbol, quote.price.takeIf { quote.symbol == symbol }, quote.change24h.takeIf { quote.symbol == symbol },
                quote.url.takeIf { quote.symbol == symbol } ?: "", e.message ?: "No data.")
        }
        quote = next
        val app = ApplicationManager.getApplication()
        if (app.isDisposed) return
        app.messageBus.syncPublisher(TOPIC).quoteChanged(next)
    }

    override fun dispose() {
        task?.cancel(false)
        task = null
    }

    companion object {
        val TOPIC: Topic<Listener> = Topic.create("web3coverage quote", Listener::class.java)

        fun get(): PriceService = ApplicationManager.getApplication().getService(PriceService::class.java)
    }
}
