package com.namnh.nichee.core.model

data class ScanProgress(
    val isScanning: Boolean = false,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val errorMessage: String? = null,
)
