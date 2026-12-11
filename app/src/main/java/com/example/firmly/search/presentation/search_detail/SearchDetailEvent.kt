package com.example.firmly.search.presentation.search_detail

import com.example.firmly.core.domain.util.DataError

interface SearchDetailEvent {
    data class Error(val error: DataError): SearchDetailEvent
    data class Success(val message: String): SearchDetailEvent
}
