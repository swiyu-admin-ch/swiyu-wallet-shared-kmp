package ch.admin.foitt.swiyu.shared.consistency.domain

import ch.admin.foitt.swiyu.shared.dcql.model.ClaimsPathPointer
import ch.admin.foitt.swiyu.shared.dcql.model.ClaimsPathPointerComponent
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

internal fun ClaimsPathPointer.isTechnicalClaim(technicalClaims: Collection<String>): Boolean {
    val name = (lastOrNull() as? ClaimsPathPointerComponent.String)?.name ?: return false
    return name in technicalClaims && (size == 1 || name == "_sd")
}

/** 
 * claim value by claims path pointer
 */
internal fun JsonObject.claimsByPath(technicalClaims: Set<String> = emptySet()): Map<ClaimsPathPointer, JsonElement> =
    buildMap { traverse(emptyList(), this@claimsByPath, technicalClaims) }

private fun MutableMap<ClaimsPathPointer, JsonElement>.traverse(
    path: ClaimsPathPointer,
    value: JsonElement,
    technicalClaims: Set<String>,
) {
    when (value) {
        is JsonObject if value.isNotEmpty() -> {
            value.forEach { (name, member) ->
                val memberPath = path + ClaimsPathPointerComponent.String(name)
                // not traversing down technical claims like _sd or cnf, keeping their structure
                if (memberPath.isTechnicalClaim(technicalClaims)) {
                    put(memberPath, member)
                } else {
                    traverse(memberPath, member, technicalClaims)
                }
            }
        }

        is JsonArray if value.isNotEmpty() -> {
            value.forEachIndexed { index, element ->
                traverse(path + ClaimsPathPointerComponent.Index(index), element, technicalClaims)
            }
        }

        else -> {
            put(path, value)
        }
    }
}
