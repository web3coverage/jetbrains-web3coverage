package com.web3coverage.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiTest {
    @Test
    fun tagReplacesTrackingAndKeepsFragment() {
        val out = Api.tag("https://web3coverage.com/en/?utm_source=mcp&utm_medium=ai&utm_campaign=x#n=abc", "news")
        assertEquals("https://web3coverage.com/en/?utm_source=jetbrains&utm_medium=addon&utm_campaign=news#n=abc", out)
    }

    @Test
    fun tagKeepsOtherParamsAndForeignLinks() {
        assertEquals(
            "https://web3coverage.com/en/coin/bitcoin?a=1&utm_source=jetbrains&utm_medium=addon&utm_campaign=p",
            Api.tag("https://web3coverage.com/en/coin/bitcoin?a=1&utm_source=mcp", "p"),
        )
        assertEquals("https://example.com/x?utm_source=mcp", Api.tag("https://example.com/x?utm_source=mcp", "p"))
        assertEquals("", Api.tag("", "p"))
        assertEquals("not a url", Api.tag("not a url", "p"))
    }

    @Test
    fun formatsMoneyAndPercent() {
        assertEquals("$1.66T", Api.usd(1.66e12))
        assertEquals("$902.14B", Api.usd(902144359894.0))
        assertEquals("$44,808.00", Api.usd(44808.0))
        assertEquals("$0.04664", Api.usd(0.04664))
        assertEquals("", Api.usd(null))
        assertEquals("+3.45%", Api.pct(3.45))
        assertEquals("-4.13%", Api.pct(-4.13))
        assertEquals("0.00%", Api.pct(0.0))
        assertEquals("", Api.pct(null))
    }

    @Test
    fun fearGreedZones() {
        assertEquals("Extreme fear", Api.fearGreedZone(14))
        assertEquals("Fear", Api.fearGreedZone(26))
        assertEquals("Neutral", Api.fearGreedZone(50))
        assertEquals("Greed", Api.fearGreedZone(75))
        assertEquals("Extreme greed", Api.fearGreedZone(76))
    }

    @Test
    fun extractReadsJsonAndSse() {
        val json = """{"jsonrpc":"2.0","id":1,"result":{"structuredContent":{"coins":[{"symbol":"BTC","price_usd":1.5,"name":null}]}}}"""
        val coin = Api.extract(json).list("coins").single()
        assertEquals("BTC", coin.str("symbol"))
        assertEquals(1.5, coin.num("price_usd")!!, 0.0)
        assertEquals("", coin.str("name"))
        assertEquals(null, coin.num("missing"))
        assertTrue(Api.extract("event: message\ndata: $json\n").list("coins").isNotEmpty())
    }

    @Test
    fun extractRejectsErrorsAndGarbage() {
        assertThrows(Api.ApiException::class.java) { Api.extract("""{"error":{"message":"bad"}}""") }
        assertThrows(Api.ApiException::class.java) { Api.extract("""{"result":{}}""") }
        assertThrows(Api.ApiException::class.java) { Api.extract("<html>") }
        assertThrows(Api.ApiException::class.java) { Api.extract("{broken") }
    }

    @Test
    fun settingsNormalizeSymbol() {
        assertEquals("ETH", Settings.normalize(" eth "))
        assertEquals("BTC", Settings.normalize(""))
        assertEquals("BTC", Settings.normalize(null))
        assertEquals("AB1", Settings.normalize("a-b/1"))
    }

    @Test
    fun widgetText() {
        assertEquals("BTC …", PriceWidget.text(PriceService.Quote("BTC", null, null, "", null)))
        assertEquals("BTC $44,808.00 -4.13%", PriceWidget.text(PriceService.Quote("BTC", 44808.0, -4.13, "", null)))
        assertEquals("BTC $44,808.00", PriceWidget.text(PriceService.Quote("BTC", 44808.0, null, "", null)))
    }
}
