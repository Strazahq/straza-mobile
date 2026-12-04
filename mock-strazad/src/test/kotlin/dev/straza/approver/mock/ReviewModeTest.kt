package dev.straza.approver.mock

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ReviewModeTest {

    private val started = mutableListOf<MockStrazad>()
    private val client: HttpClient = HttpClient.newHttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    @AfterTest
    fun tearDown() {
        started.forEach { it.close() }
    }

    private fun reviewMock(token: String = "REVIEW-CODE"): MockStrazad =
        MockStrazad(
            enrollToken = token,
            publicUrl = "https://demo.example",
            plainHttp = true,
            reviewPage = true,
        ).start(0).also { started.add(it) }

    @Test
    fun `qr behind a proxy advertises the public url and omits the pin`() {
        val mock = reviewMock()
        val payload = json.parseToJsonElement(mock.qrPayload()).jsonObject
        assertEquals("https://demo.example", payload["servers"]!!.jsonArray[0].jsonPrimitive.content)
        assertFalse("pin" in payload)
    }

    @Test
    fun `dev default still pins its own certificate`() {
        val mock = MockStrazad().start(0).also { started.add(it) }
        val payload = json.parseToJsonElement(mock.qrPayload()).jsonObject
        assertEquals(mock.spkiPin, payload["pin"]!!.jsonPrimitive.content)
        assertEquals("https://localhost:${mock.port}", payload["servers"]!!.jsonArray[0].jsonPrimitive.content)
    }

    @Test
    fun `review page serves instructions and the qr png, get only`() {
        val mock = reviewMock(token = "STRAZA-TEST-TOKEN")
        val base = "http://127.0.0.1:${mock.port}"

        val page = get("$base/review")
        assertEquals(200, page.statusCode())
        val html = page.body().decodeToString()
        assertTrue("STRAZA-TEST-TOKEN" in html)
        assertTrue("https://demo.example" in html)

        val png = get("$base/review/qr.png")
        assertEquals(200, png.statusCode())
        assertEquals("image/png", png.headers().firstValue("Content-Type").get())
        assertEquals(0x89.toByte(), png.body()[0]) // PNG signature

        val post = client.send(
            HttpRequest.newBuilder(URI.create("$base/review"))
                .POST(HttpRequest.BodyPublishers.noBody()).build(),
            HttpResponse.BodyHandlers.ofByteArray(),
        )
        assertEquals(405, post.statusCode())
    }

    @Test
    fun `without the review flag the page does not exist`() {
        val mock = MockStrazad(plainHttp = true).start(0).also { started.add(it) }
        assertEquals(404, get("http://127.0.0.1:${mock.port}/review").statusCode())
    }

    @Test
    fun `dev controls do not exist on the review deployment`() {
        val mock = reviewMock()
        assertEquals(404, post("http://127.0.0.1:${mock.port}/mock/outage?status=503&seconds=60", "").statusCode())
        assertEquals(404, post("http://127.0.0.1:${mock.port}/mock/expire-tokens", "").statusCode())
        assertEquals(404, post("http://127.0.0.1:${mock.port}/mock/token-ttl?seconds=60", "").statusCode())
        assertEquals(404, post("http://127.0.0.1:${mock.port}/mock/min-app-build?build=29", "").statusCode())
        assertEquals(404, get("http://127.0.0.1:${mock.port}/mock/bearer?serial=1").statusCode())
        assertEquals(404, post("http://127.0.0.1:${mock.port}/mock/seed?tool=jira:close_issue", "").statusCode())
        assertEquals(404, post("http://127.0.0.1:${mock.port}/mock/seed?tool=github:create_issue&args=issue", "").statusCode())
        assertEquals(404, post("http://127.0.0.1:${mock.port}/mock/seed?tool=github:create_issue&args=cut-issue", "").statusCode())
        assertEquals(404, post("http://127.0.0.1:${mock.port}/mock/decide-token?on=false", "").statusCode())
        assertEquals(404, post("http://127.0.0.1:${mock.port}/mock/project-name?name=Other", "").statusCode())
    }

    @Test
    fun `dev controls seed a hold and answer a decision without a token`() {
        val mock = MockStrazad(enrollToken = "REVIEW-CODE", plainHttp = true, devControls = true)
            .start(0).also { started.add(it) }
        val base = "http://127.0.0.1:${mock.port}"
        val (bearer, keyPair, _) = enroll(mock)

        assertEquals(400, post("$base/mock/seed", "").statusCode())
        assertEquals(400, post("$base/mock/seed?tool=jira:close_issue&ttl=0", "").statusCode())
        val seeded = post("$base/mock/seed?tool=jira:close_issue&requester=scout&ttl=600", "")
        assertEquals(200, seeded.statusCode())
        val id = json.parseToJsonElement(seeded.body()).jsonObject["id"]!!.jsonPrimitive.content
        val row = pendingRows(mock, bearer).single { it["id"]!!.jsonPrimitive.content == id }
        assertEquals("close_issue", row["summary"]!!.jsonObject["tool_name"]!!.jsonPrimitive.content)
        assertEquals("scout", row["requester"]!!.jsonObject["username"]!!.jsonPrimitive.content)
        assertEquals("hold", row["class"]!!.jsonPrimitive.content)

        assertEquals(400, post("$base/mock/decide-token?on=maybe", "").statusCode())
        assertEquals(200, post("$base/mock/decide-token?on=false", "").statusCode())
        val answer = post("$base/v1/approver/decide", decideBody(row, keyPair, renew = true), bearer)
        assertEquals(200, answer.statusCode())
        assertEquals(setOf("state"), json.parseToJsonElement(answer.body()).jsonObject.keys)
        assertEquals(200, get("$base/v1/approver/pending", bearer).statusCode(), "the bearer was not ended")

        assertEquals(200, post("$base/mock/decide-token?on=true", "").statusCode())
        val nextId = mock.seedRequest()
        val next = pendingRows(mock, bearer).single { it["id"]!!.jsonPrimitive.content == nextId }
        val renewed = json.parseToJsonElement(post("$base/v1/approver/decide", decideBody(next, keyPair, renew = true), bearer).body())
        assertTrue("device_token" in renewed.jsonObject)
    }

    @Test
    fun `a renamed deployment's name comes with a renewal and with a decision's token only`() {
        val mock = MockStrazad(enrollToken = "REVIEW-CODE", plainHttp = true, devControls = true)
            .start(0).also { started.add(it) }
        val base = "http://127.0.0.1:${mock.port}"
        val (_, keyPair, deviceId) = enroll(mock)

        assertEquals(400, post("$base/mock/project-name", "").statusCode())
        assertEquals(400, post("$base/mock/project-name?name=%20", "").statusCode())
        assertEquals(405, post("$base/mock/project-name?name=Other", "", method = "DELETE").statusCode())
        assertEquals(200, post("$base/mock/project-name?name=Acme%20EU", "").statusCode())
        val read = json.parseToJsonElement(get("$base/mock/project-name").body().decodeToString()).jsonObject
        assertEquals("Acme EU", read["project_name"]!!.jsonPrimitive.content)

        val renamed = """{"id":"prj_mock","name":"Acme EU"}"""
        val refreshed = refresh(mock, deviceId, keyPair)
        assertEquals(renamed, refreshed["project"].toString())
        val bearer = refreshed["device_token"]!!.jsonPrimitive.content

        val first = mock.seedRequest()
        val second = mock.seedRequest()
        val plainRow = pendingRows(mock, bearer).single { it["id"]!!.jsonPrimitive.content == first }
        val plain = json.parseToJsonElement(post("$base/v1/approver/decide", decideBody(plainRow, keyPair, renew = false), bearer).body())
        assertEquals(setOf("state"), plain.jsonObject.keys)
        val row = pendingRows(mock, bearer).single { it["id"]!!.jsonPrimitive.content == second }
        val answer = json.parseToJsonElement(post("$base/v1/approver/decide", decideBody(row, keyPair, renew = true), bearer).body()).jsonObject
        assertTrue("device_token" in answer)
        assertEquals(renamed, answer["project"].toString())

        val enrolled = json.parseToJsonElement(post("$base/v1/approver/enroll", enrollBody(newKeyPair())).body()).jsonObject
        assertEquals(renamed, enrolled["project"].toString())
    }

    @Test
    fun `a seed with the issue arguments stores a body of several lines in the server's layout`() {
        val mock = MockStrazad(enrollToken = "REVIEW-CODE", plainHttp = true, devControls = true)
            .start(0).also { started.add(it) }
        val base = "http://127.0.0.1:${mock.port}"
        val (bearer, _, _) = enroll(mock)

        assertEquals(400, post("$base/mock/seed?tool=github:create_issue&args=other", "").statusCode())
        val seeded = post("$base/mock/seed?tool=github:create_issue&args=issue", "")
        assertEquals(200, seeded.statusCode())
        val id = json.parseToJsonElement(seeded.body()).jsonObject["id"]!!.jsonPrimitive.content
        val row = pendingRows(mock, bearer).single { it["id"]!!.jsonPrimitive.content == id }
        assertEquals("false", row["args_truncated"]!!.jsonPrimitive.content)
        assertEquals("issue-create-needs-human", row["rule_id"]!!.jsonPrimitive.content)
        assertEquals(
            "agent says: the nightly export failed again, filing it for the data team",
            row["justification"]!!.jsonPrimitive.content,
        )
        val preview = row["args_preview"]!!.jsonPrimitive.content

        // One object with one entry per line at a 2-space indent, the keys in
        // the server's sorted order, and no raw tab or line break in a value.
        val lines = preview.split('\n')
        assertEquals("{", lines.first())
        assertEquals("}", lines.last())
        val entries = lines.drop(1).dropLast(1)
        assertEquals(listOf("body", "repo", "title"), entries.map { it.removePrefix("  \"").substringBefore('"') })
        assertTrue(entries.all { it.startsWith("  \"") && !it.startsWith("   ") }, preview)
        assertFalse('\t' in preview)

        val body = json.parseToJsonElement(preview).jsonObject["body"]!!.jsonPrimitive.content.split('\n')
        assertEquals(13, body.size)
        assertEquals("## What happened", body.first())
        assertTrue("" in body)
        assertTrue(body.any { it.startsWith("1. ") })
        assertEquals(1, body.count { it.startsWith("\t") })

        val bare = json.parseToJsonElement(post("$base/mock/seed?tool=jira:close_issue", "").body()).jsonObject["id"]!!.jsonPrimitive.content
        val bareRow = pendingRows(mock, bearer).single { it["id"]!!.jsonPrimitive.content == bare }
        assertNull(bareRow["args_preview"])
        assertEquals("disable-user-needs-human", bareRow["rule_id"]!!.jsonPrimitive.content)
    }

    @Test
    fun `a seed with the cut issue arguments stores a body cut in the server's layout`() {
        val mock = MockStrazad(enrollToken = "REVIEW-CODE", plainHttp = true, devControls = true)
            .start(0).also { started.add(it) }
        val base = "http://127.0.0.1:${mock.port}"
        val (bearer, _, _) = enroll(mock)

        val seeded = post("$base/mock/seed?tool=github:create_issue&args=cut-issue", "")
        assertEquals(200, seeded.statusCode())
        val id = json.parseToJsonElement(seeded.body()).jsonObject["id"]!!.jsonPrimitive.content
        val row = pendingRows(mock, bearer).single { it["id"]!!.jsonPrimitive.content == id }
        assertEquals("true", row["args_truncated"]!!.jsonPrimitive.content)
        assertEquals("5210", row["args_bytes"]!!.jsonPrimitive.content)
        assertEquals("issue-create-needs-human", row["rule_id"]!!.jsonPrimitive.content)
        val preview = row["args_preview"]!!.jsonPrimitive.content
        assertTrue(preview.encodeToByteArray().size <= 2048, "${preview.length}")

        // One entry per line at a 2-space indent, the whole entries in sorted
        // order and the cut one after them.
        val lines = preview.split('\n')
        assertEquals("{", lines.first())
        assertEquals("}", lines.last())
        val entries = lines.drop(1).dropLast(1)
        assertEquals(listOf("repo", "title", "body"), entries.map { it.removePrefix("  \"").substringBefore('"') })
        assertTrue(entries.all { it.startsWith("  \"") && !it.startsWith("   ") }, preview)

        // One mark with a space on each side, a head of several lines before it
        // and a tail of a few after it, in a value that parses back as JSON.
        val body = json.parseToJsonElement(preview).jsonObject["body"]!!.jsonPrimitive.content
        val mark = " ...[3162 bytes elided]... "
        assertEquals(1, body.windowed(mark.length).count { it == mark })
        assertEquals(1, Regex("bytes elided").findAll(body).count())
        val head = body.substringBefore(mark)
        val tail = body.substringAfter(mark)
        assertEquals("## What happened", head.lines().first())
        assertTrue(head.lines().size > 5, head)
        assertTrue(tail.lines().size in 3..12, tail)
        // The server keeps three quarters of its budget before the mark.
        assertEquals(3, head.length * 4 / (head.length + tail.length))
    }

    @Test
    fun `dev controls declare and lift an outage and expire tokens`() {
        val mock = MockStrazad(enrollToken = "REVIEW-CODE", plainHttp = true, devControls = true)
            .start(0).also { started.add(it) }
        val base = "http://127.0.0.1:${mock.port}"
        val (token, _) = enroll(mock)
        assertEquals(200, get("$base/v1/approver/pending", bearer = token).statusCode())

        assertEquals(200, post("$base/mock/outage?status=503&seconds=60", "").statusCode())
        val down = get("$base/v1/approver/pending", bearer = token)
        assertEquals(503, down.statusCode())
        assertEquals("20", down.headers().firstValue("Retry-After").orElse(null))
        assertEquals("service_unavailable", json.parseToJsonElement(down.body().decodeToString()).jsonObject["code"]!!.jsonPrimitive.content)
        // An outage covers the whole API, enroll included.
        assertEquals(503, post("$base/v1/approver/enroll", "{}").statusCode())
        // The controls stay reachable during the outage, so it can be lifted early.
        assertEquals(200, post("$base/mock/outage?seconds=0", "").statusCode())
        assertEquals(200, get("$base/v1/approver/pending", bearer = token).statusCode())

        assertEquals(200, post("$base/mock/expire-tokens", "").statusCode())
        val expired = get("$base/v1/approver/pending", bearer = token)
        assertEquals(401, expired.statusCode())
        assertEquals("token_expired", json.parseToJsonElement(expired.body().decodeToString()).jsonObject["code"]!!.jsonPrimitive.content)

        assertEquals(400, post("$base/mock/token-ttl?seconds=0", "").statusCode())
        assertEquals(200, post("$base/mock/token-ttl?seconds=120", "").statusCode())
        assertEquals(
            "120",
            json.parseToJsonElement(get("$base/mock/token-ttl").body().decodeToString()).jsonObject["token_ttl_seconds"]!!.jsonPrimitive.content,
        )
        val (_, _) = enroll(mock) // enrollment still works with the new lifetime
    }

    @Test
    fun `a renewed token ends the older tokens of the same device only`() {
        val mock = MockStrazad(enrollToken = "REVIEW-CODE", plainHttp = true).start(0).also { started.add(it) }
        val pending = "http://127.0.0.1:${mock.port}/v1/approver/pending"
        val (first, keyPair, deviceId) = enroll(mock)
        val (otherDevice, _, _) = enroll(mock)

        val second = renew(mock, deviceId, keyPair)
        val third = renew(mock, deviceId, keyPair)

        for (older in listOf(first, second)) {
            val refused = get(pending, bearer = older)
            assertEquals(401, refused.statusCode())
            assertEquals("token_expired", json.parseToJsonElement(refused.body().decodeToString()).jsonObject["code"]!!.jsonPrimitive.content)
        }
        assertEquals(200, get(pending, bearer = third).statusCode())
        assertEquals(200, get(pending, bearer = otherDevice).statusCode(), "another device keeps its token")
    }

    @Test
    fun `tokens live seven days unless told otherwise`() {
        val mock = MockStrazad(enrollToken = "REVIEW-CODE", plainHttp = true).start(0).also { started.add(it) }
        assertEquals(604_800L, mock.tokenTtl())
        val response = post("http://127.0.0.1:${mock.port}/v1/approver/enroll", enrollBody(newKeyPair()))
        assertEquals("604800", json.parseToJsonElement(response.body()).jsonObject["expires_in"]!!.jsonPrimitive.content)
    }

    @Test
    fun `a minimum build refuses an outdated app on pending, history and decide only`() {
        val mock = MockStrazad(enrollToken = "REVIEW-CODE", plainHttp = true, devControls = true)
            .start(0).also { started.add(it) }
        val base = "http://127.0.0.1:${mock.port}"
        val requestId = mock.seedRequest()
        val (bearer, keyPair, deviceId) = enroll(mock)
        // Off by default: an app that sends no build is served.
        assertEquals(200, get("$base/v1/approver/pending", bearer).statusCode())

        assertEquals(200, post("$base/mock/min-app-build?build=29", "").statusCode())
        for (build in listOf(null, "28", "0", "", "abc", "29.0", "1234567890", "-29")) {
            val refused = get("$base/v1/approver/pending", bearer, appHeaders(build))
            assertEquals(426, refused.statusCode(), "build $build")
            val body = json.parseToJsonElement(refused.body().decodeToString()).jsonObject
            assertEquals("app_outdated", body["code"]!!.jsonPrimitive.content)
            assertEquals("29", body["min_app_build"]!!.jsonPrimitive.content)
            assertTrue(body["error"]!!.jsonPrimitive.content.isNotBlank())
        }
        for (build in listOf("29", "30", "0029")) {
            assertEquals(200, get("$base/v1/approver/pending", bearer, appHeaders(build)).statusCode(), "build $build")
        }
        assertEquals(426, get("$base/v1/approver/history", bearer, appHeaders("28")).statusCode())
        val row = pendingRows(mock, bearer, appHeaders("29")).single { it["id"]!!.jsonPrimitive.content == requestId }
        val refusedDecision = post("$base/v1/approver/decide", decideBody(row, keyPair, renew = true), bearer, appHeaders("28"))
        assertEquals(426, refusedDecision.statusCode())
        assertTrue(pendingRows(mock, bearer, appHeaders("29")).any { it["id"]!!.jsonPrimitive.content == requestId }, "nothing was recorded")

        // Registration, renewal and removal work in an outdated build.
        assertEquals(200, post("$base/v1/approver/push", """{"kind":"fcm","token_or_endpoint":"t"}""", bearer, method = "PUT").statusCode())
        assertEquals(200, post("$base/v1/approver/push", """{"kind":"fcm","token_or_endpoint":"t"}""", bearer, method = "DELETE").statusCode())
        val renewed = renew(mock, deviceId, keyPair)
        assertEquals(201, post("$base/v1/approver/enroll", enrollBody(newKeyPair())).statusCode())

        assertEquals(200, post("$base/mock/min-app-build?build=0", "").statusCode())
        assertEquals(200, get("$base/v1/approver/pending", renewed).statusCode())
        assertEquals(204, post("$base/v1/approver/enrollment", "", renewed, method = "DELETE").statusCode())
    }

    @Test
    fun `the bearer checks come before the minimum build`() {
        val mock = MockStrazad(enrollToken = "REVIEW-CODE", plainHttp = true, initialMinAppBuild = 29).start(0).also { started.add(it) }
        val (bearer, _, _) = enroll(mock)
        mock.expireTokens()
        val expired = get("http://127.0.0.1:${mock.port}/v1/approver/pending", bearer, appHeaders("28"))
        assertEquals(401, expired.statusCode())
        assertEquals("token_expired", json.parseToJsonElement(expired.body().decodeToString()).jsonObject["code"]!!.jsonPrimitive.content)
        assertEquals(401, get("http://127.0.0.1:${mock.port}/v1/approver/history", "not-a-token", appHeaders("28")).statusCode())
    }

    @Test
    fun `a decision that asks for a token gets one and the older token ends`() {
        val mock = MockStrazad(enrollToken = "REVIEW-CODE", plainHttp = true).start(0).also { started.add(it) }
        val base = "http://127.0.0.1:${mock.port}"
        val first = mock.seedRequest()
        val second = mock.seedRequest()
        val (bearer, keyPair, _) = enroll(mock)

        // Without the field the answer is the state alone.
        val plainRow = pendingRows(mock, bearer).single { it["id"]!!.jsonPrimitive.content == first }
        val plain = json.parseToJsonElement(post("$base/v1/approver/decide", decideBody(plainRow, keyPair, renew = false), bearer).body()).jsonObject
        assertEquals(setOf("state"), plain.keys)
        assertEquals(200, get("$base/v1/approver/pending", bearer).statusCode())

        val row = pendingRows(mock, bearer).single { it["id"]!!.jsonPrimitive.content == second }
        val answer = post("$base/v1/approver/decide", decideBody(row, keyPair, renew = true), bearer)
        assertEquals(200, answer.statusCode())
        val body = json.parseToJsonElement(answer.body()).jsonObject
        assertEquals("approved", body["state"]!!.jsonPrimitive.content)
        assertEquals("604800", body["expires_in"]!!.jsonPrimitive.content)
        val fresh = body["device_token"]!!.jsonPrimitive.content
        assertNotEquals(bearer, fresh)

        val ended = get("$base/v1/approver/pending", bearer)
        assertEquals(401, ended.statusCode())
        assertEquals("token_expired", json.parseToJsonElement(ended.body().decodeToString()).jsonObject["code"]!!.jsonPrimitive.content)
        assertEquals(200, get("$base/v1/approver/pending", fresh).statusCode())
    }

    @Test
    fun `the call log keeps the app headers and names a bearer by its number`() {
        val mock = MockStrazad(enrollToken = "REVIEW-CODE", plainHttp = true, devControls = true)
            .start(0).also { started.add(it) }
        val base = "http://127.0.0.1:${mock.port}"
        val (first, _, _) = enroll(mock)
        val (second, _, _) = enroll(mock)
        get("$base/v1/approver/pending", second, appHeaders("29", version = "0.1.28"))
        get("$base/v1/approver/pending", first)

        val calls = mock.approverCalls().filter { it.path == "/v1/approver/pending" }
        assertEquals(
            listOf(
                MockStrazad.Call("GET", "/v1/approver/pending", 200, "0.1.28", "29", 2),
                MockStrazad.Call("GET", "/v1/approver/pending", 200, null, null, 1),
            ),
            calls,
        )
        val enrollCall = mock.approverCalls().first()
        assertEquals("/v1/approver/enroll", enrollCall.path)
        assertNull(enrollCall.bearerSerial)

        // A test reads a bearer back by its number to show it was replaced.
        val read = get("$base/mock/bearer?serial=2")
        assertEquals(second, json.parseToJsonElement(read.body().decodeToString()).jsonObject["bearer"]!!.jsonPrimitive.content)
        assertEquals(404, get("$base/mock/bearer?serial=99").statusCode())
    }

    @Test
    fun `tick prunes the expired and keeps one hold and one ticket live`() {
        val mock = reviewMock()
        mock.seedRequest(tool = "old:gone", ttlSeconds = -5)

        mock.reviewTick()

        val (bearer, _) = enroll(mock)
        val rows = pendingRows(mock, bearer)
        assertEquals(2, rows.size)
        assertTrue(rows.none { it["summary"]!!.jsonObject["tool_name"]!!.jsonPrimitive.content == "gone" })
        assertEquals(1, rows.count { it["class"]?.jsonPrimitive?.content == "ticket" })
    }

    @Test
    fun `a decided hold is replaced by the next tick`() {
        val mock = reviewMock()
        mock.reviewTick()
        val (bearer, keyPair) = enroll(mock)

        val hold = pendingRows(mock, bearer).first { it["class"]?.jsonPrimitive?.content != "ticket" }
        val id = hold["id"]!!.jsonPrimitive.content
        val challenge = hold["challenge"]!!.jsonPrimitive.content
        val ts = System.currentTimeMillis() / 1000
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(keyPair.private)
            update("$id\napprove\n$challenge\n$ts".toByteArray(Charsets.UTF_8))
            sign()
        }
        val decide = post(
            "http://127.0.0.1:${mock.port}/v1/approver/decide",
            """{"request_id":"$id","verdict":"approve","challenge":"$challenge","ts":$ts,""" +
                """"signature":"${Base64.getEncoder().encodeToString(signature)}"}""",
            bearer,
        )
        assertEquals(200, decide.statusCode())

        mock.reviewTick()

        val after = pendingRows(mock, bearer)
        assertTrue(after.none { it["id"]!!.jsonPrimitive.content == id })
        assertEquals(1, after.count { it["class"]?.jsonPrimitive?.content != "ticket" })
        assertEquals(1, after.count { it["class"]?.jsonPrimitive?.content == "ticket" })
    }

    @Test
    fun `oversized bodies are refused`() {
        val mock = reviewMock()
        val response = post("http://127.0.0.1:${mock.port}/v1/approver/enroll", "x".repeat(70 * 1024))
        assertEquals(413, response.statusCode())
    }

    private fun get(url: String, bearer: String? = null, headers: Map<String, String> = emptyMap()): HttpResponse<ByteArray> {
        val builder = HttpRequest.newBuilder(URI.create(url)).GET()
        bearer?.let { builder.header("Authorization", "Bearer $it") }
        headers.forEach { (name, value) -> builder.header(name, value) }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray())
    }

    private fun post(
        url: String,
        body: String,
        bearer: String? = null,
        headers: Map<String, String> = emptyMap(),
        method: String = "POST",
    ): HttpResponse<String> {
        val builder = HttpRequest.newBuilder(URI.create(url))
            .method(method, HttpRequest.BodyPublishers.ofString(body))
        bearer?.let { builder.header("Authorization", "Bearer $it") }
        headers.forEach { (name, value) -> builder.header(name, value) }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
    }

    /** The two app headers, the build left out when [build] is null. */
    private fun appHeaders(build: String?, version: String = "0.1.28"): Map<String, String> =
        mapOf("X-Straza-App-Version" to version) + (build?.let { mapOf("X-Straza-App-Build" to it) } ?: emptyMap())

    private fun newKeyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    private fun enrollBody(keyPair: KeyPair): String =
        """{"enroll_token":"REVIEW-CODE","device":{"name":"test","platform":"android",""" +
            """"key_alg":"ecdsa-p256","public_key":"${Base64.getEncoder().encodeToString(keyPair.public.encoded)}",""" +
            """"key_security_level":"software","attestation":{"kind":"none"}}}"""

    /** A signed approval of [row], asking for a fresh token when [renew] is set. */
    private fun decideBody(row: JsonObject, keyPair: KeyPair, renew: Boolean): String {
        val id = row["id"]!!.jsonPrimitive.content
        val challenge = row["challenge"]!!.jsonPrimitive.content
        val ts = System.currentTimeMillis() / 1000
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(keyPair.private)
            update("$id\napprove\n$challenge\n$ts".toByteArray(Charsets.UTF_8))
            sign()
        }
        return """{"request_id":"$id","verdict":"approve","challenge":"$challenge","ts":$ts,""" +
            """"signature":"${Base64.getEncoder().encodeToString(signature)}"""" + (if (renew) ""","renew_token":true}""" else "}")
    }

    /** Enrolls a fresh key and returns its bearer, the key pair and the approver device id. */
    private fun enroll(mock: MockStrazad): Triple<String, KeyPair, String> {
        val keyPair = newKeyPair()
        val body = enrollBody(keyPair)
        val response = post("http://127.0.0.1:${mock.port}/v1/approver/enroll", body)
        assertEquals(201, response.statusCode())
        val enrolled = json.parseToJsonElement(response.body()).jsonObject
        return Triple(
            enrolled["device_token"]!!.jsonPrimitive.content,
            keyPair,
            enrolled["approver_device_id"]!!.jsonPrimitive.content,
        )
    }

    /** Renews the bearer of [deviceId] with its enrolled key and returns the new one. */
    private fun renew(mock: MockStrazad, deviceId: String, keyPair: KeyPair): String =
        refresh(mock, deviceId, keyPair)["device_token"]!!.jsonPrimitive.content

    /** Renews the bearer of [deviceId] with its enrolled key and returns the whole answer. */
    private fun refresh(mock: MockStrazad, deviceId: String, keyPair: KeyPair): JsonObject {
        val base = "http://127.0.0.1:${mock.port}"
        val challenge = json.parseToJsonElement(
            post("$base/v1/approver/refresh/challenge", """{"approver_device_id":"$deviceId"}""").body(),
        ).jsonObject["challenge"]!!.jsonPrimitive.content
        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(keyPair.private)
            update("refresh\n$deviceId\n$challenge".toByteArray(Charsets.UTF_8))
            sign()
        }
        val response = post(
            "$base/v1/approver/refresh",
            """{"approver_device_id":"$deviceId","challenge":"$challenge",""" +
                """"signature":"${Base64.getEncoder().encodeToString(signature)}"}""",
        )
        assertEquals(200, response.statusCode())
        return json.parseToJsonElement(response.body()).jsonObject
    }

    private fun pendingRows(mock: MockStrazad, bearer: String, headers: Map<String, String> = emptyMap()): List<JsonObject> {
        val response = get("http://127.0.0.1:${mock.port}/v1/approver/pending", bearer, headers)
        assertEquals(200, response.statusCode())
        return json.parseToJsonElement(response.body().decodeToString()).jsonArray.map { it.jsonObject }
    }
}
