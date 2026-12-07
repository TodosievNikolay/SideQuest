package com.example.sidequest.feature.quest

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow

/** A failed read can be retried without replacing the owner or its other running jobs. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <T> reloadableState(
    reloadRequests: Flow<Int>,
    loading: T,
    failed: (Throwable) -> T,
    source: () -> Flow<T>,
): Flow<T> = reloadRequests.flatMapLatest {
    flow {
        emit(loading)
        emitAll(source())
    }.catch { error ->
        if (error is CancellationException) throw error
        emit(failed(error))
    }
}
