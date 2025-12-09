package com.dicoding.sugree

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.dicoding.sugree.databinding.ActivityScanBinding
import com.dicoding.sugree.helper.TFLiteHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream

class ScanActivity : AppCompatActivity() {

    private lateinit var binding: ActivityScanBinding
    private var currentImageUri: Uri? = null
    private var tfliteHelper: TFLiteHelper? = null

    companion object {
        const val TAG = "ScanActivity"
        const val IMAGE_URI = "img_uri"
        const val DAILY_SUGAR_LIMIT = "daily_limit"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityScanBinding.inflate(layoutInflater)
        setContentView(binding.root)

        initializeTFLite()
        setupUI()
        setupClickListeners()
    }

    private fun initializeTFLite() {
        try {
            Log.d(TAG, "🔄 Initializing TFLite model...")
            showLoadingState(true)

            tfliteHelper = TFLiteHelper(this)

            // ✅ panggil langsung dari helper
            Log.d(TAG, "📊 Model Info: ${tfliteHelper!!.getInterpreterInfo()}")
            Log.d(TAG, "Classes: ${tfliteHelper!!.getClassNames().take(5)}...")

            showLoadingState(false)
            Log.d(TAG, "✅ TFLite model initialized successfully")

            binding.btnScan.isEnabled = true
            binding.btnScan.text = "SCAN"

        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to initialize TFLite model", e)
            showLoadingState(false)
            showError("Error loading AI model: ${e.message}")
            binding.btnScan.isEnabled = false
            binding.btnScan.text = "Model Unavailable"
            tfliteHelper = null
        }
    }

    private fun setupUI() {
        currentImageUri = intent.getStringExtra(IMAGE_URI)?.let { Uri.parse(it) }

        if (currentImageUri == null) {
            showError("No image to scan")
            finish()
            return
        }

        binding.ivPreview.setImageURI(currentImageUri)
        Log.d(TAG, "✅ Image loaded: $currentImageUri")
        binding.btnScan.isEnabled = true
        binding.btnScan.text = "SCAN"
    }

    private fun setupClickListeners() {
        binding.btnScan.setOnClickListener {
            if (tfliteHelper?.isInitialized() == true) {
                scanImage()
            } else {
                showError("AI model not available. Please restart the app.")
            }
        }

        binding.btnRetry?.setOnClickListener { scanImage() }
    }

    private fun scanImage() {
        currentImageUri?.let { uri ->
            lifecycleScope.launch {
                try {
                    showScanProgress(true)
                    Log.d(TAG, "🔍 Starting scan process...")

                    val bitmap = withContext(Dispatchers.IO) { uriToBitmap(uri) }
                    if (bitmap == null) {
                        showError("Failed to load image for scanning")
                        showScanProgress(false)
                        return@launch
                    }

                    val startTime = System.currentTimeMillis()

                    // 🚀 Run inference (sudah auto-softmax di helper)
                    val (drinkName, confidence) = withContext(Dispatchers.Default) {
                        tfliteHelper!!.classifyImageWithConfidence(bitmap)
                    }

                    val elapsed = System.currentTimeMillis() - startTime
                    val confidencePercent = (confidence * 100).toInt()

                    Log.d(TAG, "🎯 Classified: $drinkName (${confidencePercent}%) in ${elapsed}ms")

                    bitmap.recycle()

                    val drinkInfo = getDrinkInfo(drinkName)
                    displayScanResults(drinkName, drinkInfo, confidencePercent, elapsed)
                    
                    // Hitung maxVolumeML untuk disimpan ke history
                    val kaloriPrefs = getSharedPreferences("KALORI_PREFS", Context.MODE_PRIVATE)
                    val dailyLimit = kaloriPrefs.getInt("DAILY_SUGAR_LIMIT", 25)
                    val maxVolumeML = calculateMaxVolume(drinkInfo.sugarContent, dailyLimit)
                    
                    saveToHistory(uri.toString(), drinkName, drinkInfo.sugarContent, confidencePercent, maxVolumeML)

                    // ✅ Tampilkan result dengan delay, tanpa mempedulikan confidence
                    binding.root.postDelayed({
                        moveToResult(drinkName, drinkInfo.sugarContent, confidencePercent, uri)
                    }, 1000)

                } catch (e: Exception) {
                    Log.e(TAG, "❌ Error during scanning", e)
                    showError("Scan error: ${e.message}")
                } finally {
                    showScanProgress(false)
                }
            }
        } ?: showError("No image to scan")
    }

    private fun uriToBitmap(uri: Uri): Bitmap? {
        return try {
            val inputStream: InputStream? = contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()
            Log.d(TAG, "📷 Bitmap created: ${bitmap?.width}×${bitmap?.height}")
            bitmap
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error converting URI to Bitmap", e)
            null
        }
    }

    private fun getDrinkInfo(drinkName: String): DrinkInfo {
        val drinkDatabase = mapOf(
            "cimory milk hazelnut" to DrinkInfo("Cimory Milk Hazelnut", "10g per 125ml", 8.0f, 125, "Milk Drink"),
            "cimory susu matcha" to DrinkInfo("Cimory Susu Matcha", "9g per 125ml", 7.2f, 125, "Milk Drink"),
            "cimory drink mixed berry" to DrinkInfo("Cimory Drink Mixed Berry", "25g per 240ml", 10.4f, 240, "Yogurt Drink"),
            "cimory drink blueberry" to DrinkInfo("Cimory Drink Blueberry", "25g per 240ml", 10.4f, 240, "Yogurt Drink"),
            "cimory bites berry blend" to DrinkInfo("Cimory Bites Berry Blend", "13g per 100ml", 13.0f, 100, "Yogurt Drink"),
            "cimory bites strawberry mango" to DrinkInfo("Cimory Bites Strawberry Mango", "13g per 100ml", 13.0f, 100, "Yogurt Drink"),
            "kin mixed berries" to DrinkInfo("Kin Mixed Berries", "17g per 200ml", 8.5f, 200, "Milk Drink"),
            "kin slimberries" to DrinkInfo("Kin Slimberries", "22g per 200ml", 11.0f, 200, "Milk Drink"),
            "greenfields cokelat" to DrinkInfo("Greenfields Cokelat", "25g per 250ml", 10.0f, 250, "Milk Drink"),
            "milo" to DrinkInfo("Milo", "16g per 220ml", 7.3f, 220, "Chocolate Drink"),
            "pocari sweat" to DrinkInfo("Pocari Sweat", "14g per 250ml", 5.6f, 250, "Sports Drink"),
            "sprite" to DrinkInfo("Sprite", "12g per 250ml", 4.8f, 250, "Soft Drink"),
            "golda cappuccino" to DrinkInfo("Golda Cappuccino", "19g per 200ml", 9.5f, 200, "Coffee Drink"),
            "fruit tea blackcurrant" to DrinkInfo("Fruit Tea Blackcurrant", "15g per 250ml", 6.0f, 250, "Tea Drink"),
            "teh pucuk" to DrinkInfo("Teh Pucuk", "18g per 240ml", 7.5f, 240, "Tea Drink"),
            "s-tee" to DrinkInfo("S-Tee", "8g per 195ml", 4.1f, 195, "Tea Drink"),
            "nu choco hazeltea" to DrinkInfo("Nu Choco Hazeltea", "17g per 200ml", 8.5f, 200, "Chocolate Drink"),
            "ichitan milk coffe" to DrinkInfo("Ichitan Milk Coffee", "17g per 250ml", 6.8f, 250, "Coffee Drink"),
            "ichitan mango coconut" to DrinkInfo("Ichitan Mango Coconut", "18g per 250ml", 7.2f, 250, "Juice Drink")
        )
        return drinkDatabase[drinkName.lowercase()] ?: DrinkInfo(drinkName, "0g per 330ml", 0f, 330, "Unknown")
    }

    private fun displayScanResults(drinkName: String, drinkInfo: DrinkInfo, confidence: Int, scanTime: Long) {
        Log.d(TAG, "📊 Scan complete: $drinkName ($confidence%) in ${scanTime}ms")
    }

    private fun calculateMaxVolume(sugarContent: String, dailySugarLimit: Int): Int {
        return try {
            val sugarRegex = """(\d+\.?\d*)g""".toRegex()
            val volumeRegex = """(\d+\.?\d*)ml""".toRegex()
            
            val sugarMatch = sugarRegex.find(sugarContent)
            val volumeMatch = volumeRegex.find(sugarContent)
            
            if (sugarMatch != null && volumeMatch != null) {
                val totalSugar = sugarMatch.groupValues[1].toFloat()
                val totalVolume = volumeMatch.groupValues[1].toFloat()
                
                // ✅ Jika tidak ada gula, return Int.MAX_VALUE untuk "tidak ada batasan"
                if (totalSugar == 0f) return Int.MAX_VALUE
                
                kotlin.math.floor((dailySugarLimit.toFloat() / totalSugar) * totalVolume).toInt()
            } else {
                0
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error calculating max volume", e)
            0
        }
    }
    
    private fun saveToHistory(imageUri: String, drinkName: String, sugarContent: String, confidence: Int, maxVolumeML: Int) {
        val prefs = getSharedPreferences("SCAN_HISTORY", Context.MODE_PRIVATE)
        
        // ✅ Cek apakah minuman yang sama sudah ada di hari ini
        val oneDayAgo = System.currentTimeMillis() - (24 * 60 * 60 * 1000)
        val existingEntries = prefs.all.filter { entry ->
            try {
                val timestamp = entry.key.toLong()
                if (timestamp < oneDayAgo) return@filter false
                
                val data = entry.value.toString().split("|")
                data.size >= 2 && data[1].equals(drinkName, ignoreCase = true)
            } catch (e: Exception) {
                false
            }
        }
        
        // Hapus entry lama untuk minuman yang sama
        val editor = prefs.edit()
        existingEntries.keys.forEach { oldKey ->
            editor.remove(oldKey)
            Log.d(TAG, "🗑️ Removed duplicate entry for: $drinkName at $oldKey")
        }
        
        // Simpan entry baru
        val timestamp = System.currentTimeMillis().toString()
        val historyData = "$imageUri|$drinkName|$sugarContent|$confidence%|$maxVolumeML"
        editor.putString(timestamp, historyData)
        editor.apply()
        
        Log.d(TAG, "💾 Saved to history: $drinkName at $timestamp")
        Log.d(TAG, "💾 History data: $historyData")
        Log.d(TAG, "💾 Max volume: $maxVolumeML ml")
    }

    private fun showLoadingState(loading: Boolean) {
        binding.progressIndicator?.visibility = if (loading) android.view.View.VISIBLE else android.view.View.GONE
        binding.tvLoadingText?.visibility = if (loading) android.view.View.VISIBLE else android.view.View.GONE
        if (loading) binding.tvLoadingText?.text = "Loading AI model..."
    }

    private fun showScanProgress(scanning: Boolean) {
        binding.progressScanning?.visibility = if (scanning) android.view.View.VISIBLE else android.view.View.GONE
        binding.btnScan.isEnabled = !scanning
        binding.btnScan.text = if (scanning) "Scanning..." else "SCAN"
    }

    private fun showError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        Log.e(TAG, "Error: $message")
    }

    private fun moveToResult(drinkName: String, sugarContent: String, confidence: Int, imageUri: Uri) {
        val prefs = getSharedPreferences("KALORI_PREFS", Context.MODE_PRIVATE)
        val dailyLimit = prefs.getInt("DAILY_SUGAR_LIMIT", 25)
        val intent = Intent(this, ResultActivity::class.java).apply {
            putExtra(ResultActivity.IMAGE_URI, imageUri.toString())
            putExtra(ResultActivity.DRINK_NAME, drinkName)
            putExtra(ResultActivity.SUGAR_CONTENT, sugarContent)
            putExtra(ResultActivity.CONFIDENCE, confidence)
            putExtra(ResultActivity.DAILY_LIMIT, dailyLimit)
        }
        startActivity(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            tfliteHelper?.close()
            Log.d(TAG, "✅ Resources cleaned up")
        } catch (e: Exception) {
            Log.e(TAG, "Error cleaning up resources", e)
        }
    }
}
