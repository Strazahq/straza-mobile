package dev.straza.approver.shared.net

import dev.straza.approver.shared.protocol.ProjectRef
import dev.straza.approver.shared.protocol.Verdict
import dev.straza.approver.shared.security.DevicePublicKey
import dev.straza.approver.shared.security.KeySecurityLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class StrazaApiWireTest {

    private class Sent(val path: String, val method: String, val body: String?, val headers: Map<String, String>)

    /** Records every exchange and answers each path from [answers], else 200 with [fallback]. */
    private class Recorder(
        private val answers: Map<String, HttpOutcome.Answer> = emptyMap(),
        private val fallback: String = "{}",
    ) : PinnedTransport {
        val sent = mutableListOf<Sent>()

        override suspend fun exchange(
            server: String,
            path: String,
            method: String,
            body: String?,
            bearer: String?,
            headers: Map<String, String>,
        ): HttpOutcome {
            sent += Sent(path, method, body, headers)
            return answers[path.substringBefore('?')] ?: HttpOutcome.Answer(200, fallback)
        }
    }

    private val app = AppBuild(version = "0.1.28", build = 29)

    private fun api(transport: PinnedTransport) = StrazaApi(transport, listOf("https://straza.example"), "android", app)

    private suspend fun decide(api: StrazaApi): ApiResult<DecideAnswer> =
        api.decide("token", "apr_1", Verdict.APPROVE, "nonce", 1789000000L) { ByteArray(64) }

    @Test
    fun `every approver call carries the app version and build`() = runTest {
        val transport = Recorder(
            answers = mapOf(
                "/v1/approver/enroll" to HttpOutcome.Answer(201, """{"approver_device_id":"apd_1","device_token":"t"}"""),
                "/v1/approver/pending" to HttpOutcome.Answer(200, "[]"),
                "/v1/approver/history" to HttpOutcome.Answer(200, """{"items":[],"next_cursor":""}"""),
                "/v1/approver/decide" to HttpOutcome.Answer(200, """{"state":"approved"}"""),
                "/v1/approver/refresh/challenge" to HttpOutcome.Answer(200, """{"challenge":"c"}"""),
                "/v1/approver/refresh" to HttpOutcome.Answer(200, """{"device_token":"t2","expires_in":604800}"""),
            ),
        )
        val api = api(transport)

        api.enroll("code", "d", DevicePublicKey(ByteArray(91), KeySecurityLevel.SOFTWARE))
        api.pending("t")
        api.history("t")
        decide(api)
        api.renewToken("apd_1") { ByteArray(64) }
        api.registerPush("t", PushKind.FCM, "fcm-token")
        api.unregisterPush("t", PushKind.FCM, "fcm-token")
        api.unenroll("t")

        val calls = transport.sent.map { "${it.method} ${it.path.substringBefore('?')}" }
        assertEquals(
            listOf(
                "POST /v1/approver/enroll", "GET /v1/approver/pending", "GET /v1/approver/history",
                "POST /v1/approver/decide", "POST /v1/approver/refresh/challenge", "POST /v1/approver/refresh",
                "PUT /v1/approver/push", "DELETE /v1/approver/push", "DELETE /v1/approver/enrollment",
            ),
            calls,
        )
        for (s in transport.sent) {
            assertEquals(
                mapOf("X-Straza-App-Version" to "0.1.28", "X-Straza-App-Build" to "29"),
                s.headers,
                "${s.method} ${s.path}",
            )
        }
    }

    @Test
    fun `a build the app cannot number is sent as it is`() = runTest {
        val transport = Recorder(fallback = "[]")
        StrazaApi(transport, listOf("https://straza.example"), "ios", AppBuild("", 0)).pending("t")
        assertEquals(mapOf("X-Straza-App-Version" to "", "X-Straza-App-Build" to "0"), transport.sent.single().headers)
    }

    @Test
    fun `the decide body asks for a fresh token outside the signed message`() = runTest {
        val transport = Recorder(fallback = """{"state":"approved"}""")
        var signed = ""
        api(transport).decide("token", "apr_1", Verdict.APPROVE, "nonce", 1789000000L, reason = "ok") {
            signed = it.decodeToString()
            ByteArray(64)
        }
        val body = Json.parseToJsonElement(transport.sent.single().body!!).jsonObject
        assertTrue(body["renew_token"]!!.jsonPrimitive.boolean)
        assertFalse("renew" in signed, "the signed message must not mention the renewal: $signed")
        assertEquals(5, signed.split("\n").size, "the signed message keeps its five lines")
    }

    // The decide answer

    private suspend fun decideAnswer(body: String): DecideAnswer {
        val result = decide(api(Recorder(fallback = body)))
        assertIs<ApiResult.Ok<DecideAnswer>>(result, body)
        return result.value
    }

    @Test
    fun `a decide answer with a token carries it and its lifetime`() = runTest {
        val answer = decideAnswer("""{"state":"approved","device_token":"fresh","expires_in":604800}""")
        assertEquals("approved", answer.state)
        assertEquals(RenewedToken("fresh", 604800), answer.renewed)
    }

    @Test
    fun `a decide answer without a token keeps the one the app has`() = runTest {
        assertEquals(DecideAnswer("denied", null), decideAnswer("""{"state":"denied"}"""))
    }

    @Test
    fun `a blank or non string token counts as no token and still records the decision`() = runTest {
        for (token in listOf("\"\"", "\"  \"", "null", "42", "true", "{}", "[\"t\"]")) {
            val answer = decideAnswer("""{"state":"approved","device_token":$token,"expires_in":604800}""")
            assertEquals(DecideAnswer("approved", null), answer, token)
        }
    }

    @Test
    fun `a missing or malformed lifetime reads as unknown`() = runTest {
        for (expiresIn in listOf(null, "\"soon\"", "null", "{}", "-5", "1.5")) {
            val extra = expiresIn?.let { ""","expires_in":$it""" } ?: ""
            val answer = decideAnswer("""{"state":"approved","device_token":"fresh"$extra}""")
            assertEquals(RenewedToken("fresh", 0), answer.renewed, expiresIn ?: "absent")
        }
    }

    @Test
    fun `a decide answer prints no token`() = runTest {
        val answer = decideAnswer("""{"state":"approved","device_token":"s3cr3t-value","expires_in":604800}""")
        assertFalse("s3cr3t-value" in answer.toString(), answer.toString())
    }

    // The deployment's project in an answer

    /** Values of `project` that read as absent and never fail the answer they came in. */
    private val malformedProjects = listOf(
        "\"prj_1\"", "42", "null", "true", "[]", """[{"id":"prj_1"}]""", "{}",
        """{"name":"Acme"}""", """{"id":null,"name":"Acme"}""", """{"id":42,"name":"Acme"}""",
        """{"id":{"v":"prj_1"},"name":"Acme"}""", """{"id":"","name":"Acme"}""", """{"id":"  ","name":"Acme"}""",
    )

    private suspend fun renewAnswer(body: String): RenewedToken {
        val transport = Recorder(
            answers = mapOf(
                "/v1/approver/refresh/challenge" to HttpOutcome.Answer(200, """{"challenge":"c"}"""),
                "/v1/approver/refresh" to HttpOutcome.Answer(200, body),
            ),
        )
        val result = api(transport).renewToken("apd_1") { ByteArray(64) }
        assertIs<ApiResult.Ok<RenewedToken>>(result, body)
        return result.value
    }

    private suspend fun enrollAnswer(body: String): EnrollResponse {
        val result = api(Recorder(mapOf("/v1/approver/enroll" to HttpOutcome.Answer(201, body))))
            .enroll("code", "d", DevicePublicKey(ByteArray(91), KeySecurityLevel.SOFTWARE))
        assertIs<ApiResult.Ok<EnrollResponse>>(result, body)
        return result.value
    }

    @Test
    fun `a decide answer with a token carries the deployment's project`() = runTest {
        val answer = decideAnswer(
            """{"state":"approved","device_token":"fresh","expires_in":604800,"project":{"id":"prj_1","name":"Acme EU"}}""",
        )
        assertEquals(ProjectRef("prj_1", "Acme EU"), answer.renewed?.project)
        assertEquals("fresh", answer.renewed?.deviceToken)
    }

    @Test
    fun `a decide answer's project without a token is not read`() = runTest {
        assertEquals(DecideAnswer("denied", null), decideAnswer("""{"state":"denied","project":{"id":"prj_1","name":"Acme"}}"""))
    }

    @Test
    fun `a malformed project in a decide answer reads as absent and keeps the decision and the token`() = runTest {
        for (project in malformedProjects) {
            val answer = decideAnswer("""{"state":"approved","device_token":"fresh","expires_in":604800,"project":$project}""")
            assertEquals("approved", answer.state, project)
            assertEquals("fresh", answer.renewed?.deviceToken, project)
            assertNull(answer.renewed?.project, project)
        }
    }

    @Test
    fun `a project name that is not a string reads as blank`() = runTest {
        for (name in listOf(null, "null", "42", "{}", "[\"Acme\"]")) {
            val extra = name?.let { ""","name":$it""" } ?: ""
            val answer = decideAnswer("""{"state":"approved","device_token":"fresh","project":{"id":"prj_1"$extra}}""")
            assertEquals(ProjectRef("prj_1", ""), answer.renewed?.project, name ?: "absent")
        }
    }

    @Test
    fun `a renewal answer carries the deployment's project`() = runTest {
        val renewed = renewAnswer("""{"device_token":"t2","expires_in":604800,"project":{"id":"prj_1","name":"Acme EU"}}""")
        assertEquals("t2", renewed.deviceToken)
        assertEquals(604800, renewed.expiresInSeconds)
        assertEquals(ProjectRef("prj_1", "Acme EU"), renewed.project)
    }

    @Test
    fun `a renewal answer without a project reads it as absent`() = runTest {
        assertNull(renewAnswer("""{"device_token":"t2","expires_in":604800}""").project)
    }

    @Test
    fun `a malformed project in a renewal answer reads as absent and keeps the token`() = runTest {
        for (project in malformedProjects) {
            val renewed = renewAnswer("""{"device_token":"t2","expires_in":604800,"project":$project}""")
            assertEquals("t2", renewed.deviceToken, project)
            assertNull(renewed.project, project)
        }
    }

    @Test
    fun `an enroll answer reads its project the same way`() = runTest {
        val head = """"approver_device_id":"apd_1","device_token":"t""""
        assertEquals(ProjectRef("prj_1", "Acme"), enrollAnswer("""{$head,"project":{"id":"prj_1","name":"Acme"}}""").project)
        assertNull(enrollAnswer("""{$head}""").project)
        for (project in malformedProjects) {
            assertNull(enrollAnswer("""{$head,"project":$project}""").project, project)
        }
    }

    // 426 app_outdated

    private suspend fun pendingAgainst(status: Int, body: String): ApiResult<List<PendingRequest>> =
        api(Recorder(mapOf("/v1/approver/pending" to HttpOutcome.Answer(status, body)))).pending("t")

    @Test
    fun `a 426 app_outdated names the lowest build the deployment accepts`() = runTest {
        val body = """{"error":"too old","code":"app_outdated","min_app_build":29}"""
        assertEquals(ApiResult.AppOutdated(29), pendingAgainst(426, body))
    }

    @Test
    fun `a 426 app_outdated without a usable minimum leaves it unknown`() = runTest {
        for (min in listOf(null, "\"29\"", "0", "-3", "29.5", "null", "{}")) {
            val extra = min?.let { ""","min_app_build":$it""" } ?: ""
            assertEquals(ApiResult.AppOutdated(null), pendingAgainst(426, """{"code":"app_outdated"$extra}"""), min ?: "absent")
        }
    }

    @Test
    fun `any other 426 is a server error`() = runTest {
        for (body in listOf("", "upgrade", """{"code":"something_else"}""", """{"error":"x"}""", """{"code":{"a":1}}""")) {
            val result = pendingAgainst(426, body)
            assertIs<ApiResult.ServerError>(result, body)
            assertEquals(426, result.status)
        }
    }

    @Test
    fun `app_outdated on another status is not an outdated app`() = runTest {
        val result = pendingAgainst(400, """{"code":"app_outdated","min_app_build":29}""")
        assertIs<ApiResult.ServerError>(result)
    }

    @Test
    fun `history and decide map app_outdated the same way`() = runTest {
        val outdated = HttpOutcome.Answer(426, """{"code":"app_outdated","min_app_build":29}""")
        val transport = Recorder(mapOf("/v1/approver/history" to outdated, "/v1/approver/decide" to outdated))
        assertEquals(ApiResult.AppOutdated(29), api(transport).history("t"))
        assertEquals(ApiResult.AppOutdated(29), decide(api(transport)))
    }

    @Test
    fun `an app_outdated on the refresh challenge reads as a server error`() = runTest {
        val outdated = HttpOutcome.Answer(426, """{"code":"app_outdated","min_app_build":29}""")
        val result = api(Recorder(mapOf("/v1/approver/refresh/challenge" to outdated))).renewToken("apd_1") { ByteArray(64) }
        assertIs<ApiResult.ServerError>(result)
        assertEquals(426, result.status)
        assertNull(result.message)
    }
}
