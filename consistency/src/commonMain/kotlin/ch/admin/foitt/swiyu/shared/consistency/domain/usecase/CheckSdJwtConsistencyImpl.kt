package ch.admin.foitt.swiyu.shared.consistency.domain.usecase

import ch.admin.foitt.swiyu.shared.consistency.api.CheckSdJwtConsistency
import ch.admin.foitt.swiyu.shared.consistency.api.model.ConsistencyResult
import ch.admin.foitt.swiyu.shared.consistency.domain.claimsByPath
import ch.admin.foitt.swiyu.shared.consistency.domain.isTechnicalClaim
import ch.admin.foitt.swiyu.shared.dcql.model.ClaimsPathPointer
import ch.admin.foitt.swiyu.shared.dcql.model.ClaimsPathPointerComponent
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.kapunsdk.crypto.jwe.publicJweJwk
import org.kapunsdk.util.extensions.toJsonElement
import uniffi.kapun_crypto_rust.getKidFromJwt
import uniffi.kapun_dcql_sdjwt_rust.decodeSdjwt

internal class CheckSdJwtConsistencyImpl(
    val mustBeDifferent: List<String>,
    val skippedClaims: List<String>,
    val mustBeEqual: List<String>,
) : CheckSdJwtConsistency {

    override fun checkConsistency(left: String, right: String): ConsistencyResult {
        if (hasOverlappingRules()) {
            return ConsistencyResult.Error
        }
        val technicalClaims = (mustBeEqual + mustBeDifferent + skippedClaims).toSet()
        val first = parseBatchItem(left, technicalClaims) ?: return ConsistencyResult.Error
        val second = parseBatchItem(right, technicalClaims) ?: return ConsistencyResult.Error
        if (!hasSameDid(first.kid, second.kid) || first.disclosureHashes.any { it in second.disclosureHashes }) {
            return ConsistencyResult.Error
        }
        return if (claimsMatch(first.claimsByPath, second.claimsByPath)) {
            ConsistencyResult.Ok
        } else {
            ConsistencyResult.Error
        }
    }

    private fun hasOverlappingRules(): Boolean = mustBeEqual.any { it in mustBeDifferent || it in skippedClaims } ||
        mustBeDifferent.any { it in skippedClaims }

    private fun parseBatchItem(raw: String, technicalClaims: Set<String>): BatchItem? = runCatching {
        val jwt = decodeSdjwt(raw)
        val kid = getKidFromJwt(jwt.originalJwt) ?: return null
        val claims = jwt.claims.toJsonElement() as? JsonObject ?: return null
        BatchItem(kid, claims.claimsByPath(technicalClaims), jwt.disclosuresMap.keys)
    }.getOrNull()

    private fun claimsMatch(
        left: Map<ClaimsPathPointer, JsonElement>,
        right: Map<ClaimsPathPointer, JsonElement>,
    ): Boolean {
        return left.keys == right.keys && left.all { (path, value) ->
            val other = right.getValue(path)
            when {
                path.isTechnicalClaim(skippedClaims) -> true
                path.isTechnicalClaim(mustBeDifferent) -> {
                    if (path.last() == ClaimsPathPointerComponent.String("cnf")) {
                        hasDifferentPublicKeys(value, other)
                    } else {
                        value != other
                    }
                }
                // business claim
                else -> value == other
            }
        }
    }

    private fun hasDifferentPublicKeys(first: JsonElement, second: JsonElement): Boolean {
        val left = getJwk(first) ?: return false
        val right = getJwk(second) ?: return false
        return left != right
    }

    private fun getJwk(value: JsonElement): Map<String, JsonElement>? {
        val jwk = (value as? JsonObject)?.get("jwk") as? JsonObject ?: return null
        val publicKey = runCatching { publicJweJwk(jwk) }.getOrNull() ?: return null
        // The same holder key can have a different kid, alg, or use. Ignore those fields for key equality.
        return publicKey - setOf("kid", "alg", "use")
    }

    private fun hasSameDid(kid1: String, kid2: String): Boolean {
        if (kid1.count { it == '#' } != 1 || kid2.count { it == '#' } != 1) {
            return false
        }
        val did = kid1.substringBefore('#')
        return did.isNotBlank() && did == kid2.substringBefore('#')
    }
}

private class BatchItem(
    val kid: String,
    val claimsByPath: Map<ClaimsPathPointer, JsonElement>,
    val disclosureHashes: Set<String>,
)
