package com.dicoding.sugree

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.dicoding.sugree.databinding.FragmentHomeBinding
import kotlin.math.roundToInt

class HomeFragment : Fragment() {
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private var currentImageUri: Uri? = null

    private lateinit var launcherGallery: ActivityResultLauncher<PickVisualMediaRequest>
    private lateinit var launcherIntentCamera: ActivityResultLauncher<Uri>
    private lateinit var cameraPermissionLauncher: ActivityResultLauncher<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        registerLaunchers()
    }

    private fun registerLaunchers() {
        launcherGallery = registerForActivityResult(
            ActivityResultContracts.PickVisualMedia()
        ) { uri: Uri? ->
            if (uri != null) {
                currentImageUri = uri
                moveToScan()
            }
        }

        cameraPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted ->
            if (isGranted) {
                launchCamera()
            } else {
                showToast("Camera permission is required to take pictures")
            }
        }

        launcherIntentCamera = registerForActivityResult(
            ActivityResultContracts.TakePicture()
        ) { isSuccess ->
            if (isSuccess) {
                moveToScan()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        binding.root.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupInitialState()
    }

    private fun setupInitialState() {
        loadUserData()
        setupClickListeners()
    }

    private fun loadUserData() {
        try {
            if (!isAdded) return

            val kaloriPrefs = requireActivity().getSharedPreferences("KALORI_PREFS", Context.MODE_PRIVATE)
            val userName = kaloriPrefs.getString("USER_NAME", "User") ?: "User"
            val age = kaloriPrefs.getInt("AGE", 25)
            val isMale = kaloriPrefs.getBoolean("IS_MALE", true)
            val activityLevel = kaloriPrefs.getInt("ACTIVITY_LEVEL", 0)
            val heightCm = kaloriPrefs.getFloat("HEIGHT", 170f)
            val weightKg = kaloriPrefs.getFloat("WEIGHT", 70f)

            binding.tvUsername.text = userName

            if (weightKg > 0 && heightCm > 0 && age > 0) {
                // Hitung kalori harian dan batas gula
                val result = calculateDailySugarLimit(
                    weightKg = weightKg,
                    heightCm = heightCm,
                    age = age,
                    isMale = isMale,
                    activityLevel = activityLevel
                )

                // Simpan batas gula harian
                kaloriPrefs.edit()
                    .putInt("DAILY_SUGAR_LIMIT", result.sugarLimit)
                    .putInt("DAILY_CALORIES", result.dailyCalories)
                    .apply()

                // Tampilkan batas kalori harian
                binding.tvCalResult.text = "${result.dailyCalories} kkal"
                binding.tvSugarLimit.text = "${result.sugarLimit} gram"
            } else {
                binding.tvCalResult.text = "No Data"
                binding.tvSugarLimit.text = "$DEFAULT_SUGAR_LIMIT gram"
                showToast("Please complete your profile first")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading user data: ${e.message}")
            showToast("Error loading profile data")
        }
    }

    data class NutritionResult(
        val dailyCalories: Int,
        val sugarLimit: Int
    )

    private fun calculateDailySugarLimit(
        weightKg: Float,
        heightCm: Float,
        age: Int,
        isMale: Boolean,
        activityLevel: Int
    ): NutritionResult {
        try {
            // Hitung BMR menggunakan rumus Harris-Benedict (Revised)
            val bmr = if (isMale) {
                // Pria: BMR = 88,362 + (13,397 × BB) + (4,799 × TB) - (5,677 × Usia)
                88.362 + (13.397 * weightKg) + (4.799 * heightCm) - (5.677 * age)
            } else {
                // Wanita: BMR = 447,593 + (9,247 × BB) + (3,098 × TB) - (4,330 × Usia)
                447.593 + (9.247 * weightKg) + (3.098 * heightCm) - (4.330 * age)
            }

            Log.d(TAG, "BMR Calculation: Weight=$weightKg kg, Height=$heightCm cm, Age=$age, Gender=${if(isMale) "Male" else "Female"}, BMR=$bmr")

            // Faktor aktivitas sesuai WHO
            val activityMultiplier = when (activityLevel) {
                0 -> 1.2   // Sedentary
                1 -> 1.375 // Lightly active
                2 -> 1.55  // Moderately active
                3 -> 1.725 // Very active
                4 -> 1.9   // Extra active
                else -> 1.2
            }

            // Hitung total kalori harian
            val dailyCalories = (bmr * activityMultiplier).roundToInt()

            // Hitung batas gula (5% dari total kalori)
            val maxSugarCalories = dailyCalories * 0.05

            // Konversi kalori gula ke gram (1g gula = 4 kalori)
            val sugarLimitGrams = (maxSugarCalories / 4).roundToInt()

            Log.d(TAG, "Daily Calories: $dailyCalories kkal, Sugar Limit: $sugarLimitGrams g")

            return NutritionResult(
                dailyCalories = dailyCalories,
                sugarLimit = sugarLimitGrams
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error calculating nutrition: ${e.message}")
            return NutritionResult(
                dailyCalories = 2000,
                sugarLimit = DEFAULT_SUGAR_LIMIT
            )
        }
    }

    private fun setupClickListeners() {
        binding.apply {
            btnCamera.setOnClickListener { startCamera() }
            btnUpload.setOnClickListener { startGallery() }
        }
    }

    private fun startCamera() {
        if (!isAdded) return

        when {
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED -> {
                launchCamera()
            }
            shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) -> {
                showToast("Camera permission is required")
            }
            else -> {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    private fun startGallery() {
        try {
            if (!isAdded) return
            launcherGallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (e: Exception) {
            Log.e(TAG, "Error launching gallery: ${e.message}")
            showToast("Failed to open gallery")
        }
    }

    private fun launchCamera() {
        try {
            if (!isAdded) return
            currentImageUri = getImageUri(requireContext())
            currentImageUri?.let { uri ->
                launcherIntentCamera.launch(uri)
            } ?: throw Exception("Failed to generate image URI")
        } catch (e: Exception) {
            Log.e(TAG, "Error launching camera: ${e.message}")
            showToast("Failed to launch camera")
        }
    }

    private fun getImageUri(context: Context): Uri? {
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_${System.currentTimeMillis()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        }
        return context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        )
    }

    private fun moveToScan() {
        if (!isAdded) return

        currentImageUri?.let { uri ->
            try {
                val kaloriPrefs = requireActivity().getSharedPreferences("KALORI_PREFS", Context.MODE_PRIVATE)
                val dailyLimit = kaloriPrefs.getInt("DAILY_SUGAR_LIMIT", DEFAULT_SUGAR_LIMIT)
                Log.d(TAG, "Daily sugar limit: $dailyLimit")

                Intent(requireContext(), ScanActivity::class.java).apply {
                    // Gunakan konstanta yang sama dengan yang ada di ResultActivity
                    putExtra("img_uri", uri.toString())
                    putExtra("daily_limit", dailyLimit)
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
                    startActivity(this)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error moving to scan: ${e.message}")
                showToast("Failed to process image")
            }
        } ?: run {
            showToast("No image selected")
        }
    }

    private fun showToast(message: String) {
        if (isAdded) {
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "HomeFragment"
        const val DEFAULT_SUGAR_LIMIT = 25 // Default WHO recommendation in grams
    }
}