package ch.admin.foitt.swiyu.shared.dcql.model

typealias ClaimsPathPointer = List<ClaimsPathPointerComponent>

sealed interface ClaimsPathPointerComponent {
    data class String(val name: kotlin.String) : ClaimsPathPointerComponent

    data class Index(val index: Int) : ClaimsPathPointerComponent

    data object Null : ClaimsPathPointerComponent
}
