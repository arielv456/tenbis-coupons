package tenbis.app.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import tenbis.core.Vendor
import tenbis.core.chain
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The phone holds the only copy of my vouchers, and a file that fails to decode is read as empty.
 * So a file written before vouchers kept their chain must still load, every voucher in it.
 */
class LocalStoreChainsTest {
    private fun legacyFile(): File =
        File.createTempFile("legacy", ".json").apply {
            deleteOnExit()
            writeText(
                """
                {"vouchers":[
                  {"orderId":"1","barcode":"99990000111122223301","vendor":"SHUFERSAL","amount":15,"expiresOn":"2028-11-01","manualUsed":true,"usedAt":1794400000000},
                  {"orderId":"2","barcode":"99990000111122223302","vendor":"OTHER","amount":15,"source":"TENBIS"}
                ],"settings":{}}
                """.trimIndent(),
            )
        }

    @Test
    fun `a store written before chains were kept still loads every voucher`() =
        runTest {
            val vouchers = LocalStore(legacyFile()).vouchers.first().associateBy { it.orderId }

            assertEquals(2, vouchers.size)
            assertEquals("שופרסל", vouchers.getValue("1").chain.name)
            assertEquals(1794400000000L, vouchers.getValue("1").usedAt)
            assertEquals(Vendor.OTHER, vouchers.getValue("2").vendor)
            assertNull(vouchers.getValue("2").chainId)
            assertEquals("אחר", vouchers.getValue("2").chain.name)
        }
}
