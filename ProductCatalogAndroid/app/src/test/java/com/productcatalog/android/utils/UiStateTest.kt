package com.productcatalog.android.utils

import com.productcatalog.android.data.model.ApiResult
import org.junit.Assert.assertEquals
import org.junit.Test

class UiStateTest {

    @Test
    fun `Success result maps to Success state`() {
        assertEquals(UiState.Success(42), ApiResult.Success(42).toUiState())
    }

    @Test
    fun `Error result maps to Error state with message`() {
        assertEquals(UiState.Error("boom"), ApiResult.Error("boom", 500).toUiState())
    }
}
