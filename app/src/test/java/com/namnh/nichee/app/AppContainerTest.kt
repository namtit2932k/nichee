package com.namnh.nichee.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertSame
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppContainerTest {

    @Test
    fun defaultContainer_exposesStandardDispatchers() {
        val container = AppContainer()
        assertSame(Dispatchers.IO, container.ioDispatcher)
        assertSame(Dispatchers.Default, container.defaultDispatcher)
    }

    @Test
    fun customDispatchers_areInjectedForTesting() {
        val testDispatcher = StandardTestDispatcher()
        val container = AppContainer(
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher,
        )
        assertSame(testDispatcher, container.ioDispatcher)
        assertSame(testDispatcher, container.defaultDispatcher)
    }
}
