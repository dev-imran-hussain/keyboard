package com.fastkeyboard.core.coroutines

import kotlinx.coroutines.CoroutineDispatcher

/**
 * Abstraction over coroutine dispatchers so core engine components remain
 * testable on the JVM without Android framework dependencies.
 */
interface DispatcherProvider {
    val mainImmediate: CoroutineDispatcher
    val default: CoroutineDispatcher
    val io: CoroutineDispatcher
}
