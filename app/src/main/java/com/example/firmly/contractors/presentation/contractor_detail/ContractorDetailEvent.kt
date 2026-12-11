package com.example.firmly.contractors.presentation.contractor_detail

import com.example.firmly.core.domain.util.DataError

interface ContractorDetailEvent {
    data class Error(val error: DataError): ContractorDetailEvent
    data class Success(val message: String): ContractorDetailEvent
}