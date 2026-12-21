package ch.admin.foitt.swiyu.shared.consistency.api

import ch.admin.foitt.swiyu.shared.consistency.api.model.ConsistencyResult

interface CheckSdJwtConsistency {
    /**
     * Checks consistency of two SD-JWTs. Consistency means:
     * - Have the same "user-claims"
     * - Have different cryptographic key material
     * - Have different salts for the disclosures
     *
     * @param left SD-JWT to compare
     * @param right SD-JWT to compare
     *
     * @return [ConsistencyResult] showing if the two SD-JWTs are consistent according to the rules above.
     */
    fun checkConsistency(left: String, right: String): ConsistencyResult
}
