package com.web3coverage.crypto

import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.components.JBTabbedPane
import com.intellij.ui.table.JBTable
import com.intellij.util.ui.UIUtil
import java.awt.Component
import java.awt.Container
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Runs the real tool window panel inside the IDE test environment against the live endpoint:
 * every tab must fill with rows, the status bar text must show a price, and each tab is painted to a PNG.
 */
class PanelLiveTest : BasePlatformTestCase() {
    private fun <T : Component> find(root: Component, type: Class<T>, out: MutableList<T> = mutableListOf()): List<T> {
        if (type.isInstance(root)) out.add(type.cast(root))
        if (root is Container) for (c in root.components) find(c, type, out)
        return out
    }

    private fun layout(c: Component) {
        c.doLayout()
        if (c is Container) for (child in c.components) layout(child)
    }

    fun testTabsFillAndRender() {
        val panel = Panel(project)
        panel.setSize(900, 560)
        panel.reload(false)
        val pane = find(panel, JBTabbedPane::class.java).single()
        val tables = find(panel, JBTable::class.java)
        assertEquals(4, tables.size)
        val deadline = System.currentTimeMillis() + 40_000
        while (System.currentTimeMillis() < deadline && tables.any { it.rowCount == 0 }) {
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
            Thread.sleep(100)
        }
        val dir = File(System.getProperty("w3c.shots", "build/shots")).apply { mkdirs() }
        for (i in 0 until pane.tabCount) {
            val title = pane.getTitleAt(i)
            val table = tables[i]
            assertTrue("$title has no rows: ${table.emptyText.text}", table.rowCount > 0)
            assertTrue("$title has no columns", table.columnCount >= 2)
            for (r in 0 until table.rowCount) for (col in 0 until table.columnCount) {
                val v = table.getValueAt(r, col)?.toString().orEmpty()
                assertFalse("$title row $r col $col: $v", v.contains("null") || v.contains("NaN") || v.contains("undefined"))
            }
            pane.selectedIndex = i
            layout(panel); layout(panel)
            val img = UIUtil.createImage(panel, 900, 560, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            panel.printAll(g)
            g.dispose()
            ImageIO.write(img, "png", File(dir, "panel-${title.lowercase()}.png"))
            println("TAB $title rows=${table.rowCount} cols=${(0 until table.columnCount).map { table.getColumnName(it) }} first=${(0 until table.columnCount).map { table.getValueAt(0, it) }}")
        }
    }

    fun testStatusBarQuote() {
        val service = PriceService.get()
        service.refresh(true)
        val deadline = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < deadline && service.quote.price == null) {
            PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
            Thread.sleep(100)
        }
        val text = PriceWidget.text(service.quote)
        println("WIDGET $text")
        assertTrue(text, Regex("""^[A-Z0-9]+ \$[\d,]+(\.\d+)? [+-]\d+\.\d\d%$""").matches(text))
    }
}
