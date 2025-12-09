package com.dicoding.sugree

// Add DrinkInfo data class
data class DrinkInfo(
    val name: String,
    val sugarContent: String,
    val sugarPer100ml: Float,
    val volumeML: Int,
    val type: String
)