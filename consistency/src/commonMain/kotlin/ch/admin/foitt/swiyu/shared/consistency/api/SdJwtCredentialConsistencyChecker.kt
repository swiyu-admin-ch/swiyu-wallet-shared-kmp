package ch.admin.foitt.swiyu.shared.consistency.api

import ch.admin.foitt.swiyu.shared.consistency.domain.usecase.CheckSdJwtConsistencyImpl

class SdJwtCredentialConsistencyChecker(
    mustBeDifferent: List<String> = listOf("cnf", "status"),
    skippedClaims: List<String> = listOf("_sd"),
    mustBeEqual: List<String> = listOf("exp", "iat", "nbf"),
) : CheckSdJwtConsistency by CheckSdJwtConsistencyImpl(mustBeDifferent, skippedClaims, mustBeEqual)
