package ch.admin.foitt.swiyu.shared.consistency.domain.usecase

import ch.admin.foitt.swiyu.shared.consistency.api.CalculateClaimDiff
import ch.admin.foitt.swiyu.shared.consistency.api.model.ClaimDiff
import ch.admin.foitt.swiyu.shared.consistency.domain.claimsByPath
import ch.admin.foitt.swiyu.shared.dcql.model.ClaimsPathPointer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

internal class CalculateClaimDiffImpl : CalculateClaimDiff {
    override fun calculate(oldJson: ByteArray, newJson: ByteArray): List<ClaimDiff> {
        val oldClaims = oldJson.toJsonObject().claimValues()
        val newClaims = newJson.toJsonObject().claimValues()
        return (oldClaims.keys + newClaims.keys).mapNotNull { pointer ->
            diffOf(pointer, oldClaims[pointer], newClaims[pointer])
        }
    }
}

private fun ByteArray.toJsonObject(): JsonObject = try {
    Json.parseToJsonElement(decodeToString()).jsonObject
} catch (_: SerializationException) {
    throw IllegalArgumentException("Claim set is not valid JSON")
}

/**
 * The claims that hold a value, including JSON null. Empty objects and arrays are left out, because they have
 * nothing to show, and when one is emptied or filled, its elements already appear as removed or added claims.
 */
private fun JsonObject.claimValues(): Map<ClaimsPathPointer, JsonPrimitive> = buildMap {
    claimsByPath().forEach { (pointer, value) ->
        if (value is JsonPrimitive) put(pointer, value)
    }
}

private fun diffOf(pointer: ClaimsPathPointer, old: JsonPrimitive?, new: JsonPrimitive?): ClaimDiff? = when {
    old == new -> null
    old == null -> ClaimDiff.Added(pointer, new = new?.contentOrNull)
    new == null -> ClaimDiff.Removed(pointer, old = old.contentOrNull)
    else -> ClaimDiff.Changed(pointer, old = old.contentOrNull, new = new.contentOrNull)
}
