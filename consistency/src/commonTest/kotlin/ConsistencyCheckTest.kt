import ch.admin.foitt.swiyu.shared.consistency.api.SdJwtCredentialConsistencyChecker
import ch.admin.foitt.swiyu.shared.consistency.api.model.ConsistencyResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import uniffi.kapun_crypto_rust.SoftwareKeyPair
import uniffi.kapun_crypto_rust.base64UrlEncode
import uniffi.kapun_crypto_rust.sha256Rs
import kotlin.test.Test
import kotlin.test.assertTrue

class ConsistencyCheckTest {
    private val checker = SdJwtCredentialConsistencyChecker()
    private val issuerKeyPair = SoftwareKeyPair()
    private val timestamps = json("""{"exp":1893456000,"iat":1861920000,"nbf":1862006400}""")

    @Test
    fun `asserts matching values for top-level business claims`() {
        val claims = json("""{"membership_level":"standard"}""")
        val first = makeCredential(claims)
        val matching = makeCredential(claims)
        val changed = makeCredential(json("""{"membership_level":"premium"}"""))

        assertTrue { checker.checkConsistency(first, matching) == ConsistencyResult.Ok }
        assertTrue { checker.checkConsistency(first, changed) == ConsistencyResult.Error }
    }

    @Test
    fun `rejects a claim assigned to more than one comparison rule`() {
        val credential = makeCredential(timestamps)
        val conflictingRules = listOf(
            SdJwtCredentialConsistencyChecker(mustBeDifferent = listOf("exp")),
            SdJwtCredentialConsistencyChecker(skippedClaims = listOf("iat")),
            SdJwtCredentialConsistencyChecker(skippedClaims = listOf("cnf")),
        )

        for (checker in conflictingRules) {
            val result = checker.checkConsistency(credential, credential)
            assertTrue { result == ConsistencyResult.Error }
        }
    }

    @Test
    fun `compares the traversed value of a claim`() {
        val checker = SdJwtCredentialConsistencyChecker(mustBeEqual = listOf("badge"))
        val claims = json("""{"badge":{"status":"active"}}""")
        val first = makeCredential(claims)
        val same = makeCredential(claims)
        val changed = makeCredential(json("""{"badge":{"status":"expired"}}"""))

        assertTrue { checker.checkConsistency(first, same) == ConsistencyResult.Ok }
        assertTrue { checker.checkConsistency(first, changed) == ConsistencyResult.Error }
    }

    @Test
    fun `requires top-level status to differ and status inside profile to match`() {
        val active = json("""{"profile":{"status":"active"}}""")
        val inactive = json("""{"profile":{"status":"inactive"}}""")
        val first = makeCredential(JsonObject(makeStatus(1) + active))
        val matching = makeCredential(JsonObject(makeStatus(2) + active))
        val changed = makeCredential(JsonObject(makeStatus(2) + inactive))

        assertTrue { checker.checkConsistency(first, matching) == ConsistencyResult.Ok }
        assertTrue { checker.checkConsistency(first, changed) == ConsistencyResult.Error }
    }

    @Test
    fun `asserts equal nested claim values regardless of order`() {
        val claims1 = json("""{"number":1,"string":"test","object":{"a/b":true,"~":[1,2,3]}}""")
        val claims2 = json("""{"number":1,"string":"test","object":{"a/b":false,"~":[1,2,3]}}""")
        val equalClaims = json("""{"string":"test","object":{"~":[1,2,3],"a/b":true},"number":1}""")
        val sdjwt1 = makeCredential(claims1)
        val sdjwt2 = makeCredential(claims2)

        val result = checker.checkConsistency(sdjwt1, sdjwt2)
        assertTrue { result == ConsistencyResult.Error }

        val resultEqual = checker.checkConsistency(sdjwt1, makeCredential(equalClaims))
        assertTrue { resultEqual == ConsistencyResult.Ok }
    }

    @Test
    fun `accepts different key IDs for the same issuer DID and rejects invalid or unrelated IDs`() {
        val claims = json("""{"name":"example"}""")
        val sdjwt1 = makeCredential(claims, kid = "did:example:issuer#key-1")
        val sdjwt2 = makeCredential(claims, kid = "did:example:issuer#key-2")

        val resultEqual = checker.checkConsistency(sdjwt1, sdjwt2)
        assertTrue { resultEqual == ConsistencyResult.Ok }

        for (kid in listOf("did:example:other#key-1", "did:example:issuer#key#two", "no-fragment", null)) {
            val result = checker.checkConsistency(sdjwt1, makeCredential(claims, kid = kid))
            assertTrue("kid=$kid") { result == ConsistencyResult.Error }
        }
    }

    @Test
    fun `rejects key IDs that omit the DID`() {
        val claims = json("""{"name":"example"}""")
        for ((left, right) in listOf("#" to "#", "#123" to "#456", "  #123" to "  #456")) {
            val result = checker.checkConsistency(
                makeCredential(claims, kid = left),
                makeCredential(claims, kid = right),
            )
            assertTrue { result == ConsistencyResult.Error }
        }
    }

    @Test
    fun `rejects reused disclosures and accepts identical values with fresh salts`() {
        val values = listOf(1, 2, 3)
        val sdjwt1 = credentialWithDisclosedArray(values, "example-a")
        val reused = credentialWithDisclosedArray(values, "example-a")
        val sdjwt2 = credentialWithDisclosedArray(values, "example-b")

        val resultReusedDisclosure = checker.checkConsistency(sdjwt1, reused)
        assertTrue { resultReusedDisclosure == ConsistencyResult.Error }

        val resultFreshDisclosure = checker.checkConsistency(sdjwt1, sdjwt2)
        assertTrue { resultFreshDisclosure == ConsistencyResult.Ok }
    }

    @Test
    fun `requires matching array lengths and equal values and types at each index`() {
        val sdjwt1 = credentialWithDisclosedArray(listOf(1, 2, 3), "example-a")
        val reordered = credentialWithDisclosedArray(listOf(2, 1, 3), "example-b")
        val copy = credentialWithDisclosedArray(listOf(1, 2, 3), "example-c")

        val resultNotEqual = checker.checkConsistency(sdjwt1, reordered)
        assertTrue { resultNotEqual == ConsistencyResult.Error }

        val resultEqual = checker.checkConsistency(sdjwt1, copy)
        assertTrue { resultEqual == ConsistencyResult.Ok }

        val plain = makeCredential(json("""{"array":[1,2,3]}"""))
        for (array in listOf("[1,2,4]", "[1,2]", """["1",2,3]""", """{"0":1,"1":2,"2":3}""")) {
            val sdjwt2 = makeCredential(json("""{"array":$array}"""))
            val result = checker.checkConsistency(plain, sdjwt2)
            assertTrue("array=$array") { result == ConsistencyResult.Error }
        }

        val emptyArray = makeCredential(json("""{"value":[]}"""))
        val emptyObject = makeCredential(json("""{"value":{}}"""))
        val resultDifferentTypes = checker.checkConsistency(emptyArray, emptyObject)
        assertTrue { resultDifferentTypes == ConsistencyResult.Error }
    }

    @Test
    fun `asserts distinct holder keys and distinct status entries`() {
        val key1 = makePublicKey()
        val key2 = makePublicKey()
        val sdjwt1 = makeCredential(JsonObject(makeStatus(1) + ("cnf" to key1)))
        val sdjwt2 = makeCredential(JsonObject(makeStatus(2) + ("cnf" to key2)))

        val resultDifferentKeys = checker.checkConsistency(sdjwt1, sdjwt2)
        assertTrue { resultDifferentKeys == ConsistencyResult.Ok }

        val sameKey = makeCredential(JsonObject(makeStatus(2) + ("cnf" to key1)))
        val resultSameKey = checker.checkConsistency(sdjwt1, sameKey)
        assertTrue { resultSameKey == ConsistencyResult.Error }

        val sameStatus = makeCredential(JsonObject(makeStatus(1) + ("cnf" to key2)))
        val resultSameStatus = checker.checkConsistency(sdjwt1, sameStatus)
        assertTrue { resultSameStatus == ConsistencyResult.Error }
    }

    @Test
    fun `asserts matching disclosed values inside nested arrays`() {
        val cred1 = credentialWithDisclosure("example-salt-a", "blue")
        val cred2 = credentialWithDisclosure("example-salt-b", "blue")

        val result = checker.checkConsistency(cred1, cred2)
        assertTrue { result == ConsistencyResult.Ok }
    }

    @Test
    fun `rejects different disclosed values inside nested arrays`() {
        val cred1 = credentialWithDisclosure("example-salt-a", "blue")
        val cred2 = credentialWithDisclosure("example-salt-b", "green")

        val result = checker.checkConsistency(cred1, cred2)
        assertTrue { result == ConsistencyResult.Error }
    }

    @Test
    fun `rejects malformed holder keys and the same public key under a different key ID`() {
        val cnf = makePublicKey()
        val sdjwt1 = makeCredential(buildJsonObject { put("cnf", cnf) })
        val jwk = cnf.getValue("jwk").jsonObject
        val renamed = JsonObject(jwk + ("kid" to JsonPrimitive("alternate-name")))
        val sdjwt2 = makeCredential(buildJsonObject { put("cnf", buildJsonObject { put("jwk", renamed) }) })

        val resultSameKey = checker.checkConsistency(sdjwt1, sdjwt2)
        assertTrue { resultSameKey == ConsistencyResult.Error }

        for (invalid in listOf("null", "{}", """{"jwk":"sample"}""", """{"jwk":{"kty":"EC","crv":"P-256"}}""")) {
            val result = checker.checkConsistency(sdjwt1, makeCredential(json("""{"cnf":$invalid}""")))
            assertTrue(invalid) { result == ConsistencyResult.Error }
        }
    }

    private fun credentialWithDisclosedArray(values: List<Int>, saltPrefix: String): String {
        val disclosures = values.mapIndexed { index, value -> encode("""["$saltPrefix-$index",$value]""") }
        val elements = disclosures.map { disclosure ->
            buildJsonObject { put("...", base64UrlEncode(sha256Rs(disclosure.encodeToByteArray()))) }
        }
        return makeCredential(buildJsonObject { put("array", JsonArray(elements)) }, disclosures = disclosures)
    }

    private fun credentialWithDisclosure(salt: String, value: String, claims: JsonObject = json("{}")): String {
        val disclosure = encode("""["$salt","color","$value"]""")
        val digest = base64UrlEncode(sha256Rs(disclosure.encodeToByteArray()))
        val payload = JsonObject(claims + json("""{"groups":[[{"_sd":["$digest"]}]]}"""))
        return makeCredential(payload, disclosures = listOf(disclosure))
    }

    private fun makeCredential(
        claims: JsonElement,
        kid: String? = "did:example:issuer#key",
        disclosures: List<String> = emptyList(),
    ): String {
        val header = buildJsonObject {
            put("alg", "ES256")
            put("typ", "dc+sd-jwt")
            if (kid != null) put("kid", kid)
        }
        val payload = if (claims is JsonObject) {
            JsonObject(json("""{"iss":"did:example:issuer","vct":"urn:example:badge"}""") + claims)
        } else {
            claims
        }
        val signingInput = encode(header.toString()) + "." + encode(payload.toString())
        val jwt = signingInput + "." + base64UrlEncode(issuerKeyPair.signWithKey(signingInput.encodeToByteArray()))
        return (listOf(jwt) + disclosures).joinToString("~", postfix = "~")
    }

    private fun makeStatus(index: Int): JsonObject =
        json("""{"status":{"status_list":{"idx":$index,"uri":"https://example.org/status"}}}""")

    private fun makePublicKey(): JsonObject = buildJsonObject {
        put("jwk", json(SoftwareKeyPair().jwkString()))
    }

    private fun json(input: String): JsonObject = Json.parseToJsonElement(input).jsonObject

    private fun encode(value: String): String = base64UrlEncode(value.encodeToByteArray())
}
