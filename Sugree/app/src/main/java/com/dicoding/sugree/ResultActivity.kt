package com.dicoding.sugree

import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import com.dicoding.sugree.databinding.ActivityResultBinding

class ResultActivity : AppCompatActivity() {

    private lateinit var binding: ActivityResultBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityResultBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Get data from intent
        val results = intent.getStringExtra(RESULTS)
        val drinkName = intent.getStringExtra(DRINK_NAME)
        val sugarContent = intent.getStringExtra(SUGAR_CONTENT)
        val confidence = intent.getIntExtra(CONFIDENCE, 0)
        val imageUri = intent.getStringExtra(IMAGE_URI)

        // ✅ Gunakan gambar statis result.png, tidak tampilkan foto hasil scan
        // Foto hasil scan akan diteruskan ke riwayat melalui ScanActivity

        // Handle new data format with calorie calculation
        if (drinkName != null && sugarContent != null) {
            displayRecommendationResult(drinkName, sugarContent, confidence)
        }
        // Backward compatibility
        else if (results != null) {
            displayFormattedResult(results)
        }
        else {
            binding.resultText.text = "No scan results available"
        }
    }

    // ✅ UPDATED: Simplified display with consumption recommendation
    private fun displayRecommendationResult(drinkName: String, sugarContent: String, confidence: Int) {
        try {
            // Format drink name
            val formattedDrinkName = formatDrinkName(drinkName)

            // Get daily sugar limit from SharedPreferences (already calculated in HomeFragment)
            val kaloriPrefs = getSharedPreferences("KALORI_PREFS", Context.MODE_PRIVATE)
            val dailySugarLimit = kaloriPrefs.getInt("DAILY_SUGAR_LIMIT", 25)

            Log.d(TAG, "Daily sugar limit from prefs: $dailySugarLimit")

            // Calculate recommended consumption
            val recommendation = calculateConsumptionRecommendation(
                sugarContent, dailySugarLimit
            )

            // ✅ UPDATED: Tampilkan pesan khusus untuk minuman tanpa gula
            val result = if (recommendation.sugarPer100ml == 0f) {
                "Minuman ini tidak mengandung gula"
            } else {
                """
                Kandungan Gula:
                ${recommendation.sugarPer100ml}g/100ml
                
                Rekomendasi Konsumsi:
                Anda Hanya Boleh Mengkonsumsi Minuman Ini Sebanyak ~ ${recommendation.maxVolumeML}ml
            """.trimIndent()
            }

            // Apply styling
            val spannableResult = SpannableString(result)
            val boldStyle = StyleSpan(Typeface.BOLD)

            if (recommendation.sugarPer100ml > 0f) {
                // ✅ SIMPLIFIED: Bold only the main headers untuk minuman bergula
                val headers = listOf(
                    "Kandungan Gula:",
                    "Rekomendasi Konsumsi:"
                )

                headers.forEach { header ->
                    val start = result.indexOf(header)
                    if (start != -1) {
                        val end = start + header.length
                        spannableResult.setSpan(boldStyle, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
            }

            // Set the text
            binding.jenisMinumanText.text = formattedDrinkName
            binding.resultText.text = spannableResult

            Log.d(TAG, "Displayed simplified recommendation for: $formattedDrinkName")

        } catch (e: Exception) {
            Log.e(TAG, "Error displaying recommendation result", e)
            binding.resultText.text = "Error calculating recommendation"
        }
    }

    // Data class for recommendation
    data class ConsumptionRecommendation(
        val maxVolumeML: Int,
        val sugarPer100ml: Float,
        val healthWarning: String,
        val isExceedsLimit: Boolean
    )

    // ✅ UPDATED: Calculate consumption recommendation using formula: (daily limit / sugar per serving) × ml volume
    private fun calculateConsumptionRecommendation(
        sugarContent: String,
        dailySugarLimit: Int
    ): ConsumptionRecommendation {
        val sugarRegex = """(\d+\.?\d*)g""".toRegex()
        val volumeRegex = """(\d+\.?\d*)ml""".toRegex()

        val sugarMatch = sugarRegex.find(sugarContent)
        val volumeMatch = volumeRegex.find(sugarContent)

        if (sugarMatch != null && volumeMatch != null) {
            val totalSugar = sugarMatch.groupValues[1].toFloat()
            val totalVolume = volumeMatch.groupValues[1].toFloat()

            if (totalSugar == 0f) {
                return ConsumptionRecommendation(
                    maxVolumeML = totalVolume.toInt(),
                    sugarPer100ml = 0f,
                    healthWarning = "✅ Minuman tanpa gula, aman dikonsumsi kapan saja!",
                    isExceedsLimit = false
                )
            }

            // ✅ UPDATED: Menggunakan rumus: (batas gula harian / gula sajian) × ml minuman
            // Contoh: (24g / 9g) × 125ml = 333.33ml → dibulatkan menjadi 333ml
            val maxVolume = kotlin.math.floor((dailySugarLimit.toFloat() / totalSugar) * totalVolume).toInt()

            Log.d(TAG, "Calculation: ($dailySugarLimit / $totalSugar) × $totalVolume = $maxVolume ml")

            val healthWarning = when {
                maxVolume <= 0 -> "🚨 Kandungan gula terlalu tinggi untuk batas harian Anda"
                maxVolume <= totalVolume * 0.3 -> "⚠️ Hanya boleh minum sedikit"
                maxVolume <= totalVolume * 0.7 -> "⚠️ Konsumsi dalam batas wajar"
                else -> "✅ Masih aman dikonsumsi"
            }

            return ConsumptionRecommendation(
                maxVolumeML = maxVolume,
                sugarPer100ml = (totalSugar / totalVolume * 100),
                healthWarning = healthWarning,
                isExceedsLimit = maxVolume <= 0
            )
        }

        return ConsumptionRecommendation(
            maxVolumeML = 0,
            sugarPer100ml = 0f,
            healthWarning = "❌ Error: Format kandungan gula tidak valid",
            isExceedsLimit = true
        )
    }

    // Format drink name for display
    private fun formatDrinkName(drinkName: String): String {
        return drinkName
            .replace("_", " ")
            .split(" ")
            .joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
    }

    private fun displayFormattedResult(jsonString: String) {
        // Keep existing implementation for backward compatibility
        // ... (previous code)
    }

    companion object {
        const val TAG = "ResultActivity"
        const val IMAGE_URI = "img_uri"
        const val RESULTS = "results"
        const val DRINK_NAME = "drink_name"
        const val SUGAR_CONTENT = "sugar_content"
        const val CONFIDENCE = "confidence"
        const val DAILY_LIMIT = "daily_limit"
        const val CONSUMED_SUGAR = "consumed_sugar"
    }
}