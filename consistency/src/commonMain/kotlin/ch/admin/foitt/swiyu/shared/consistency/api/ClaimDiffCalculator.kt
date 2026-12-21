package ch.admin.foitt.swiyu.shared.consistency.api

import ch.admin.foitt.swiyu.shared.consistency.domain.usecase.CalculateClaimDiffImpl

class ClaimDiffCalculator : CalculateClaimDiff by CalculateClaimDiffImpl()
