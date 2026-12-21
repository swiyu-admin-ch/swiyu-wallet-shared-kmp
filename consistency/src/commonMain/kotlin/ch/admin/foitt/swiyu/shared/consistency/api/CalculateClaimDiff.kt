package ch.admin.foitt.swiyu.shared.consistency.api

import ch.admin.foitt.swiyu.shared.consistency.api.model.ClaimDiff

interface CalculateClaimDiff {
    /**
     * Returns the claims that differ between two versions of a credential.
     *
     * @throws IllegalArgumentException if either input is not a JSON object.
     */
    @Throws(IllegalArgumentException::class)
    fun calculate(oldJson: ByteArray, newJson: ByteArray): List<ClaimDiff>
}
