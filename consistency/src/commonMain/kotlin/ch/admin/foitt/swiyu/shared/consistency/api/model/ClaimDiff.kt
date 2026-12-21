package ch.admin.foitt.swiyu.shared.consistency.api.model

import ch.admin.foitt.swiyu.shared.dcql.model.ClaimsPathPointer

/**
 * Difference of a claim between two versions of a credential. [pointer] always points at a leaf (single
 * value), never at an object or array.
 *
 * The values are the claim's display value (e.g. "Bern", "30", "true"), or null when the claim holds a
 * JSON null. A claim that is absent in one version has no value for it: [Added] has no old value, [Removed] has
 * no new one.
 */
sealed interface ClaimDiff {
    val pointer: ClaimsPathPointer

    /** The claim is only in the new version */
    data class Added(override val pointer: ClaimsPathPointer, val new: String?) : ClaimDiff

    /** The claim is only in the old version */
    data class Removed(override val pointer: ClaimsPathPointer, val old: String?) : ClaimDiff

    /** The claim is in both versions with different values */
    data class Changed(override val pointer: ClaimsPathPointer, val old: String?, val new: String?) : ClaimDiff
}
