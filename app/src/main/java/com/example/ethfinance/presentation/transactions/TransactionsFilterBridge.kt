package com.example.ethfinance.presentation.transactions

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class CategoryPeriodFilter(
    val categoryIds: Set<Long?>,
    val label: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long
)

@Singleton
class TransactionsFilterBridge @Inject constructor() {
    private val _filterFlow = MutableStateFlow<CategoryPeriodFilter?>(null)
    val filterFlow: StateFlow<CategoryPeriodFilter?> = _filterFlow.asStateFlow()

    fun setFilter(filter: CategoryPeriodFilter) {
        _filterFlow.value = filter
    }

    fun clear() {
        _filterFlow.value = null
    }
}
