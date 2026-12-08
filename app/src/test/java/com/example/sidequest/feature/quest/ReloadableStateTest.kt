package com.example.sidequest.feature.quest

import java.io.IOException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReloadableStateTest {
    @Test
    fun retryAfterReadFailureLoadsSavedDataAndKeepsObservingChanges() = runBlocking {
        val reloads = MutableStateFlow(0)
        val savedData = MutableStateFlow("saved adventure")
        val observed = Channel<String>(Channel.UNLIMITED)
        var attempts = 0
        val observation = launch(start = CoroutineStart.UNDISPATCHED) {
            reloadableState(reloads, "loading", { "failed" }) {
                flow {
                    attempts++
                    if (attempts == 1) throw IOException("Temporary read failure")
                    emitAll(savedData)
                }
            }.collect { observed.send(it) }
        }
        try {
            withTimeout(2_000) {
                assertEquals("loading", observed.receive())
                assertEquals("failed", observed.receive())
                assertEquals(1, attempts)

                reloads.value++
                assertEquals("loading", observed.receive())
                assertEquals("saved adventure", observed.receive())
                assertEquals(2, attempts)

                savedData.value = "completed mission"
                assertEquals("completed mission", observed.receive())
            }
        } finally {
            observation.cancelAndJoin()
            observed.close()
        }
    }

    @Test
    fun retryCancelsThePreviousReadWithoutReportingAFailure() = runBlocking {
        val reloads = MutableStateFlow(0)
        val observed = Channel<String>(Channel.UNLIMITED)
        val cancelledReads = mutableListOf<Int>()
        val failures = mutableListOf<Throwable>()
        var attempts = 0
        val observation = launch(start = CoroutineStart.UNDISPATCHED) {
            reloadableState(reloads, "loading", { error -> failures += error; "failed" }) {
                flow {
                    val read = ++attempts
                    try {
                        emit("ready-$read")
                        awaitCancellation()
                    } finally {
                        cancelledReads += read
                    }
                }
            }.collect { observed.send(it) }
        }
        try {
            withTimeout(2_000) {
                assertEquals("loading", observed.receive())
                assertEquals("ready-1", observed.receive())
                reloads.value++
                assertEquals("loading", observed.receive())
                assertEquals("ready-2", observed.receive())
                assertEquals(listOf(1), cancelledReads)
                assertTrue(failures.isEmpty())
            }
        } finally {
            observation.cancelAndJoin()
            observed.close()
        }
        assertEquals(listOf(1, 2), cancelledReads)
        assertTrue(failures.isEmpty())
    }
}
