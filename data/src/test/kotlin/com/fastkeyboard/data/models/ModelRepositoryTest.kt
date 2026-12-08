package com.fastkeyboard.data.models

import com.fastkeyboard.core.model.ModelType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelRepositoryTest {

    @Test
    fun `default bundled lexicons are marked installed for en, hi, and hinglish`() = runTest {
        val repo = InMemoryModelRepository()
        val installed = repo.models.value.filter { it.isInstalled }
        assertEquals(3, installed.size)
        assertTrue(installed.all { it.modelType == ModelType.PREDICTION })
    }
}
