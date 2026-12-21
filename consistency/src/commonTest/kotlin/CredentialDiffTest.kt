import ch.admin.foitt.swiyu.shared.consistency.api.ClaimDiffCalculator
import ch.admin.foitt.swiyu.shared.consistency.api.model.ClaimDiff
import ch.admin.foitt.swiyu.shared.dcql.model.ClaimsPathPointerComponent.Index
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import ch.admin.foitt.swiyu.shared.dcql.model.ClaimsPathPointerComponent.String as ClaimName

class CredentialDiffTest {

    @Test
    fun `two identical credentials return empty diff`() {
        assertEquals(emptyList(), calcDiff(exampleCredential, exampleCredential))
    }

    @Test
    fun `reports the pointer and both values of a changed nested claim`() {
        val old = """{"object":{"array":[{"claim":"a"},{"claim":"b"}]}}"""
        val new = """{"object":{"array":[{"claim":"a"},{"claim":"c"}]}}"""

        assertEquals(
            listOf(
                ClaimDiff.Changed(
                    listOf(ClaimName("object"), ClaimName("array"), Index(1), ClaimName("claim")),
                    "b",
                    "c",
                ),
            ),
            calcDiff(old, new),
        )
    }

    @Test
    fun `reports added removed and changed claims without the unchanged ones`() {
        val old = """{"same":1,"changed":"a","removed":true}"""
        val new = """{"same":1,"changed":"b","added":"new"}"""

        assertEquals(
            listOf(
                ClaimDiff.Changed(
                    listOf(ClaimName("changed")),
                    "a",
                    "b",
                ),
                ClaimDiff.Removed(
                    listOf(ClaimName("removed")),
                    "true",
                ),
                ClaimDiff.Added(
                    listOf(ClaimName("added")),
                    "new",
                ),
            ),
            calcDiff(old, new),
        )
    }

    @Test
    fun `differentiates a null claim from a claim that is not present`() {
        val withJsonNull = """{"a":null,"b":1}"""
        val withAbsentNull = """{"b":1}"""

        assertEquals(
            listOf(
                ClaimDiff.Removed(listOf(ClaimName("a")), null),
            ),
            calcDiff(withJsonNull, withAbsentNull),
        )
        assertEquals(
            listOf(
                ClaimDiff.Added(listOf(ClaimName("a")), null),
            ),
            calcDiff(withAbsentNull, withJsonNull),
        )
        assertEquals(
            listOf(
                ClaimDiff.Changed(listOf(ClaimName("a")), null, "1"),
            ),
            calcDiff(withJsonNull, """{"a":1,"b":1}"""),
        )
    }

    @Test
    fun `returns a value of another type as changed`() {
        assertEquals(
            listOf(
                ClaimDiff.Changed(
                    listOf(ClaimName("value")),
                    "1",
                    "1",
                ),
            ),
            calcDiff("""{"value":1}""", """{"value":"1"}"""),
        )
    }

    @Test
    fun `compares array elements at their index so a reordered array changes every position`() {
        assertEquals(
            listOf(
                ClaimDiff.Changed(
                    listOf(ClaimName("array"), Index(0)),
                    "a",
                    "b",
                ),
                ClaimDiff.Changed(
                    listOf(ClaimName("array"), Index(1)),
                    "b",
                    "c",
                ),
                ClaimDiff.Changed(
                    listOf(ClaimName("array"), Index(2)),
                    "c",
                    "a",
                ),
            ),
            calcDiff("""{"array":["a","b","c"]}""", """{"array":["b","c","a"]}"""),
        )
    }

    @Test
    fun `returns an added or a removed array element`() {
        val shorter = """{"array":[1,2]}"""
        val longer = """{"array":[1,2,3]}"""

        assertEquals(
            listOf(
                ClaimDiff.Added(
                    listOf(ClaimName("array"), Index(2)),
                    "3",
                ),
            ),
            calcDiff(shorter, longer),
        )
        assertEquals(
            listOf(
                ClaimDiff.Removed(
                    listOf(ClaimName("array"), Index(2)),
                    "3",
                ),
            ),
            calcDiff(longer, shorter),
        )
    }

    @Test
    fun `returns only the values when objects and arrays are emptied or filled`() {
        val filled = """{"a":{"x":1},"b":[1]}"""
        val emptied = """{"a":{},"b":[]}"""

        assertEquals(
            listOf(
                ClaimDiff.Removed(
                    listOf(ClaimName("a"), ClaimName("x")),
                    "1",
                ),
                ClaimDiff.Removed(
                    listOf(ClaimName("b"), Index(0)),
                    "1",
                ),
            ),
            calcDiff(filled, emptied),
        )
        assertEquals(
            listOf(
                ClaimDiff.Added(
                    listOf(ClaimName("a"), ClaimName("x")),
                    "1",
                ),
                ClaimDiff.Added(
                    listOf(ClaimName("b"), Index(0)),
                    "1",
                ),
            ),
            calcDiff(emptied, filled),
        )
    }

    @Test
    fun `returns a whole subtree as added claim`() {
        assertEquals(
            listOf(
                ClaimDiff.Added(
                    listOf(ClaimName("a"), ClaimName("b"), ClaimName("c")),
                    "1",
                ),
            ),
            calcDiff("{}", """{"a":{"b":{"c":1}}}"""),
        )
    }

    @Test
    fun `returns every leaf of the example object when it is added`() {
        val withoutObject = JsonObject(Json.parseToJsonElement(exampleCredential).jsonObject - "object").toString()
        val obj = ClaimName("object")
        val claim = ClaimName("claim")
        val arrayObjects = ClaimName("array_objects")
        val arrayIntegers = ClaimName("array_integers")

        assertEquals(
            listOf(
                ClaimDiff.Added(listOf(obj, obj, claim), "Nested object claim"),
                ClaimDiff.Added(listOf(obj, arrayObjects, Index(0), claim), "Nested object element 1"),
                ClaimDiff.Added(listOf(obj, arrayObjects, Index(1), claim), "Nested object element 2"),
                ClaimDiff.Added(listOf(obj, claim), "Level 1 claim"),
                ClaimDiff.Added(listOf(obj, arrayIntegers, Index(0)), "1"),
                ClaimDiff.Added(listOf(obj, arrayIntegers, Index(1)), "2"),
                ClaimDiff.Added(listOf(obj, arrayIntegers, Index(2)), "3"),
            ),
            calcDiff(withoutObject, exampleCredential),
        )
    }

    @Test
    fun `does not return the credential itself when it has no claims`() {
        val empty = "{}"

        assertEquals(
            listOf(
                ClaimDiff.Removed(listOf(ClaimName("a")), "1"),
            ),
            calcDiff("""{"a":1}""", empty),
        )
        assertEquals(emptyList(), calcDiff(empty, empty))
    }

    @Test
    fun `rejects byte arrays that are not JSON without quoting them`() {
        assertFailsWith<IllegalArgumentException> {
            calcDiff("{}", """{"name":"Anna"""")
        }
    }

    private fun calcDiff(old: String, new: String) =
        ClaimDiffCalculator().calculate(old.encodeToByteArray(), new.encodeToByteArray())

    private companion object {
        val exampleCredential =
            """
            {
              "empty": "",
              "date": "2025-01-02",
              "double": 1000.111,
              "int": 1000000,
              "null": null,
              "date_time_zone": "2026-10-27, 09:37:55.240+01:00",
              "expiry_date": "2031-10-20",
              "boolean": true,
              "object": {
                "object": {
                  "claim": "Nested object claim"
                },
                "array_objects": [
                  {
                    "claim": "Nested object element 1"
                  },
                  {
                    "claim": "Nested object element 2"
                  }
                ],
                "claim": "Level 1 claim",
                "array_integers": [
                  1,
                  2,
                  3
                ]
              }
            }
            """.trimIndent()
    }
}
