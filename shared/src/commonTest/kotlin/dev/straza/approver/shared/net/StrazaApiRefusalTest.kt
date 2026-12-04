package dev.straza.approver.shared.net

import dev.straza.approver.shared.protocol.Verdict
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class StrazaApiRefusalTest {

    private class OneAnswer(private val status: Int, private val body: String) : PinnedTransport {
        override suspend fun exchange(
            server: String,
            path: String,
            method: String,
            body: String?,
            bearer: String?,
            headers: Map<String, String>,
        ) = HttpOutcome.Answer(status, this.body)
    }

    private suspend fun decideAgainst(status: Int, body: String): ApiResult<DecideAnswer> =
        StrazaApi(OneAnswer(status, body), listOf("https://straza.example"), "android", AppBuild("0.0.0-test", 1))
            .decide("token", "apr_1", Verdict.APPROVE, "nonce", 1789000000L) { ByteArray(64) }

    @Test
    fun `a 403 carries the error sentence of the envelope`() = runTest {
        val body = """{"error":"kim is now an AI agent and cannot decide.","code":"not_authorized"}"""
        assertEquals(
            ApiResult.Unauthorized(AuthRejection.FORBIDDEN, "kim is now an AI agent and cannot decide."),
            decideAgainst(403, body),
        )
    }

    @Test
    fun `a 403 without a readable error string carries no sentence`() = runTest {
        for (body in listOf("", "forbidden", """{"code":"not_authorized"}""", """{"error":null}""", """{"error":{"a":1}}""")) {
            assertEquals(ApiResult.Unauthorized(AuthRejection.FORBIDDEN, null), decideAgainst(403, body), body)
        }
    }

    @Test
    fun `a 401 carries no sentence`() = runTest {
        val body = """{"error":"challenge rejected","code":"challenge_rejected"}"""
        assertEquals(ApiResult.Unauthorized(AuthRejection.CHALLENGE_REJECTED, null), decideAgainst(401, body))
    }
}
