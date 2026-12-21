import ch.admin.foitt.swiyu.shared.dcql.model.ClaimsPathPointer
import ch.admin.foitt.swiyu.shared.dcql.model.ClaimsPathPointerComponent.Index
import ch.admin.foitt.swiyu.shared.dcql.model.ClaimsPathPointerComponent.String as ClaimName
import ch.admin.foitt.swiyu.shared.consistency.domain.claimsByPath
import ch.admin.foitt.swiyu.shared.consistency.domain.isTechnicalClaim
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClaimsByPathTest {
    @Test
    fun `configured names match at the root and only _sd also matches in nested objects`() {
        val technicalClaims = setOf("status", "_sd")
        val profile = ClaimName("profile")
        val nestedSd = listOf(profile, ClaimName("_sd"))

        assertTrue(listOf(ClaimName("status")).isTechnicalClaim(technicalClaims))
        assertFalse(listOf(ClaimName("given_name")).isTechnicalClaim(technicalClaims))
        assertFalse(listOf(profile, ClaimName("status")).isTechnicalClaim(technicalClaims))
        assertTrue(nestedSd.isTechnicalClaim(technicalClaims))
        assertFalse(nestedSd.isTechnicalClaim(setOf("status")))
    }

    @Test
    fun `indexes a null claim under a numeric object key inside an array`() {
        val claims = Json.parseToJsonElement("""{"items":[{"0":null}]}""").jsonObject
        val pointer: ClaimsPathPointer = listOf(
            ClaimName("items"),
            Index(0),
            ClaimName("0"),
        )
        assertEquals(mapOf(pointer to JsonNull), claims.claimsByPath())
    }

    @Test
    fun `indexes repeated array values at their positions`() {
        val claims = Json.parseToJsonElement("""{"roles":["reader","editor","reader"]}""").jsonObject
        val roles = ClaimName("roles")
        val expected = mapOf<ClaimsPathPointer, JsonElement>(
            listOf(roles, Index(0)) to JsonPrimitive("reader"),
            listOf(roles, Index(1)) to JsonPrimitive("editor"),
            listOf(roles, Index(2)) to JsonPrimitive("reader"),
        )
        assertEquals(expected, claims.claimsByPath())
    }

    @Test
    fun `keeps empty objects and arrays at their claim paths`() {
        val claims = Json.parseToJsonElement("""{"profile":{"address":{},"aliases":[],"active":true}}""").jsonObject
        val profile = ClaimName("profile")
        val expected = mapOf<ClaimsPathPointer, JsonElement>(
            listOf(profile, ClaimName("address")) to JsonObject(emptyMap()),
            listOf(profile, ClaimName("aliases")) to JsonArray(emptyList()),
            listOf(profile, ClaimName("active")) to JsonPrimitive(true),
        )
        assertEquals(expected, claims.claimsByPath())
    }

    @Test
    fun `indexes claims of a nested status object inside an array`() {
        val claims = Json.parseToJsonElement("""{"jobs":[{"status":{"label":"active"}}]}""").jsonObject
        val path = listOf(ClaimName("jobs"), Index(0), ClaimName("status"), ClaimName("label"))

        assertEquals(mapOf(path to JsonPrimitive("active")), claims.claimsByPath(technicalClaims = setOf("status")))
    }

    @Test
    fun `keeps technical claims while indexing other claims`() {
        val claims = Json.parseToJsonElement(
            """{"status":{"status_list":{"idx":7}},"profile":{"_sd":["digest"],"age":30}}""",
        ).jsonObject
        val profile = ClaimName("profile")
        val expected = mapOf<ClaimsPathPointer, JsonElement>(
            listOf(ClaimName("status")) to claims.getValue("status"),
            listOf(profile, ClaimName("_sd")) to JsonArray(listOf(JsonPrimitive("digest"))),
            listOf(profile, ClaimName("age")) to JsonPrimitive(30),
        )
        assertEquals(expected, claims.claimsByPath(technicalClaims = setOf("status", "_sd")))
    }
}
