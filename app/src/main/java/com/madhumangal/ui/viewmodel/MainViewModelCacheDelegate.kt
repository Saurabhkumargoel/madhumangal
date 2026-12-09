package com.madhumangal.ui.viewmodel

import com.madhumangal.core.database.AskCacheEntity
import com.madhumangal.core.database.askcache.AskCacheRepository
import com.madhumangal.core.database.askcache.AskSimilarityTestResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class MainViewModelCacheDelegate(
    private val scope: CoroutineScope,
    private val askCacheRepository: AskCacheRepository
) {
    val allEntries: StateFlow<List<AskCacheEntity>> = askCacheRepository.observeAll()
        .stateIn(scope, SharingStarted.Lazily, emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _statusFilter = MutableStateFlow<String?>(null)
    val statusFilter: StateFlow<String?> = _statusFilter.asStateFlow()

    private val _filteredEntries = MutableStateFlow<List<AskCacheEntity>>(emptyList())
    val filteredEntries: StateFlow<List<AskCacheEntity>> = _filteredEntries.asStateFlow()

    private val _similarityTestResult = MutableStateFlow<AskSimilarityTestResult?>(null)
    val similarityTestResult: StateFlow<AskSimilarityTestResult?> = _similarityTestResult.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            combine(allEntries, _searchQuery, _statusFilter) { _, query, filter ->
                query to filter
            }.collect { (query, filter) ->
                _filteredEntries.value = askCacheRepository.searchEntries(query, filter)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateStatusFilter(filter: String?) {
        _statusFilter.value = filter
    }

    fun runLiveSimilarityTest(query: String) {
        scope.launch(Dispatchers.IO) {
            _similarityTestResult.value = askCacheRepository.testLiveSimilarity(query)
        }
    }

    fun approveEntry(entryId: Long) {
        scope.launch(Dispatchers.IO) {
            askCacheRepository.updateApprovalState(entryId, AskCacheEntity.APPROVAL_APPROVED)
        }
    }

    fun editEntryResponse(entryId: Long, newResponse: String, onDone: (Boolean) -> Unit = {}) {
        scope.launch(Dispatchers.IO) {
            val updated = askCacheRepository.updateSanitizedResponse(entryId, newResponse)
            withContext(Dispatchers.Main) { onDone(updated != null) }
        }
    }

    fun deleteEntry(entryId: Long) {
        scope.launch(Dispatchers.IO) {
            askCacheRepository.deleteEntry(entryId)
        }
    }

    fun purgeUnhelpful(onDone: (Int) -> Unit = {}) {
        scope.launch(Dispatchers.IO) {
            val count = askCacheRepository.purgeUnhelpful()
            withContext(Dispatchers.Main) { onDone(count) }
        }
    }

    fun purgeAll(onDone: (Int) -> Unit = {}) {
        scope.launch(Dispatchers.IO) {
            val count = askCacheRepository.purgeAll()
            withContext(Dispatchers.Main) { onDone(count) }
        }
    }
}
