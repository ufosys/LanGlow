package com.langlow.app

import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ResourceTest {
    private val res = listOf("src/main/res", "app/src/main/res", "android/app/src/main/res")
        .map { File(it) }.first { it.isDirectory }
    private val parser = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        setFeature("http://xml.org/sax/features/external-general-entities", false)
        setFeature("http://xml.org/sax/features/external-parameter-entities", false)
    }.newDocumentBuilder()

    private fun root(path: String) = parser.parse(File(res, path)).documentElement
    private fun Element.android(name: String) = getAttributeNS("http://schemas.android.com/apk/res/android", name)

    @Test fun adaptiveIconsReferenceAllThreeSafeVectors() {
        for (name in listOf("ic_launcher", "ic_launcher_round")) {
            val icon = root("mipmap-anydpi-v26/$name.xml")
            assertEquals("adaptive-icon", icon.tagName)
            for (layer in listOf("background", "foreground", "monochrome")) {
                val node = icon.getElementsByTagName(layer).item(0) as Element
                assertEquals("@drawable/ic_launcher_$layer", node.android("drawable"))
                val vector = root("drawable/ic_launcher_$layer.xml")
                assertEquals("vector", vector.tagName)
                for (dim in listOf("Width", "Height")) {
                    assertEquals("108", vector.android("viewport$dim"))
                    assertEquals("108dp", vector.android(dim.lowercase()))
                }
                val path = vector.getElementsByTagName("path").item(0) as Element
                if (layer == "background") {
                    assertEquals("M0,0H108V108H0Z", path.android("pathData"))
                    assertTrue(vector.getElementsByTagName("gradient").length >= 2)
                }
                if (layer == "monochrome") assertEquals("evenOdd", path.android("fillType"))
            }
        }
    }

    @Test fun widgetIsResizableWithNoScheduledUpdates() {
        val info = root("xml/widget_info.xml")
        assertEquals("4", info.android("targetCellWidth"))
        assertEquals("2", info.android("targetCellHeight"))
        assertEquals("0", info.android("updatePeriodMillis"))
        val rows = root("layout/widget.xml").getElementsByTagName("LinearLayout")
        val ids = (0 until rows.length).map { (rows.item(it) as Element).android("id") }
        for (action in listOf("toggle", "white", "slot_a", "slot_b")) assertTrue("@+id/widget_$action" in ids)
        for (suffix in listOf("", "-v31", "-night-v31")) {
            val shape = root("drawable$suffix/widget_background.xml")
            assertEquals("1dp", (shape.getElementsByTagName("stroke").item(0) as Element).android("width"))
        }
    }
}
