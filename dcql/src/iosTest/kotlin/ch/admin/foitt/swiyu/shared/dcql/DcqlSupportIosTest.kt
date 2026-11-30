package ch.admin.foitt.swiyu.shared.dcql

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlinx.cinterop.BetaInteropApi
import kotlinx.serialization.SerializationException
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding

class DcqlSupportIosTest {

    private val dcqlSupport = DcqlSupport()

    @Test
    fun decodeDcqlQuery_decodesValidData() {
        val data = """
            {"credentials": [{
                "id": "identity",
                "format": "dc+sd-jwt",
                "meta": {"vct_values": ["identity"]}
            }]}
        """.trimIndent().toUtf8Data()

        val query = dcqlSupport.decodeDcqlQuery(data)

        val credential = assertNotNull(query.credentials).single()
        assertEquals("identity", credential.id)
        assertEquals("dc+sd-jwt", credential.format)
    }

    @Test
    fun decodeDcqlQuery_throwsSerializationExceptionForMalformedData() {
        val data = """{"credentials":[""".toUtf8Data()

        assertFailsWith<SerializationException> { dcqlSupport.decodeDcqlQuery(data) }
    }

    @OptIn(BetaInteropApi::class)
    private fun String.toUtf8Data(): NSData =
        requireNotNull(NSString.create(string = this).dataUsingEncoding(NSUTF8StringEncoding))
}
