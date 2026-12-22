package dev.fkr.properpcloud.source.pcloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class PCloudPublicLinkTest {
    @Test
    fun parsesSuccessfulResponse() {
        val body = """{"result":0,"linkid":1,"link":"https:\/\/u.pcloud.link\/publink\/show?code=ABC","code":"ABC"}"""
        assertEquals("https://u.pcloud.link/publink/show?code=ABC", parsePCloudPublicLinkResponse(body))
    }

    @Test
    fun surfacesApiError() {
        val error = assertThrows(IOException::class.java) {
            parsePCloudPublicLinkResponse("""{"result":2009,"error":"File not found."}""")
        }
        assertEquals("pCloud refused to create a public link: File not found.", error.message)
    }

    @Test
    fun rejectsForeignHostsAndGarbage() {
        assertThrows(IllegalArgumentException::class.java) {
            parsePCloudPublicLinkResponse("""{"result":0,"link":"https://evil.example/x"}""")
        }
        assertThrows(IOException::class.java) { parsePCloudPublicLinkResponse("not json") }
    }
}
