package com.example.firmly.search.presentation.search_list

import com.example.firmly.core.domain.contractor.ContractorListItem
import com.example.firmly.core.domain.contractor.ContractorQueryParameters
import com.example.firmly.core.domain.contractor.FIRST_PAGE

data class SearchListState(
    val contractors: List<ContractorListItem> = emptyList(),
    val queryParameters: ContractorQueryParameters = ContractorQueryParameters(),
    val isLoading: Boolean = false,
    val isNextPageLoading: Boolean = false,
    val page: Int = FIRST_PAGE,
    val endReached: Boolean = false
)
