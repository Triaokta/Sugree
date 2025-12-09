package com.dicoding.sugree

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment

class ProfileFragment : Fragment() {
    private lateinit var sharedPreferences: SharedPreferences
    private lateinit var etName: EditText
    private lateinit var etWeight: EditText
    private lateinit var etHeight: EditText
    private lateinit var etAge: EditText
    private lateinit var spinnerActivity: Spinner
    private lateinit var radioGroupGender: RadioGroup
    private lateinit var btnCalculate: Button
    private lateinit var tvResult: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_profile, container, false)
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initViews(view)
        setupActivitySpinner()
        setupListeners()
        sharedPreferences = requireContext().getSharedPreferences("KALORI_PREFS", Context.MODE_PRIVATE)
        loadSavedData()
    }

    private fun initViews(view: View) {
        etName = view.findViewById(R.id.name)
        etWeight = view.findViewById(R.id.et_weight)
        etHeight = view.findViewById(R.id.et_height)
        etAge = view.findViewById(R.id.et_age)
        spinnerActivity = view.findViewById(R.id.spinner_activity)
        radioGroupGender = view.findViewById(R.id.radio_gender)
        btnCalculate = view.findViewById(R.id.btn_calculate)
        tvResult = view.findViewById(R.id.tv_result)
    }

    private fun setupActivitySpinner() {
        val activities = arrayOf(
            "Pilih aktivitas fisik",
            "Sedentari (jarang atau tidak pernah berolahraga)",
            "Aktif ringan (olahraga 1–3 kali per minggu)",
            "Aktif sedang (olahraga 3–5 kali per minggu)",
            "Sangat aktif (olahraga 6–7 kali per minggu)",
            "Sangat berat (olahraga intens setiap hari atau pekerjaan fisik berat)"
        )

        val adapter = object : ArrayAdapter<String>(
            requireContext(),
            android.R.layout.simple_spinner_item,
            activities
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent) as TextView
                view.setPadding(8, 0, 8, 0)
                if (position == 0) {
                    view.setTextColor(ContextCompat.getColor(context, android.R.color.darker_gray))
                } else {
                    view.setTextColor(ContextCompat.getColor(context, android.R.color.black))
                }
                return view
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getDropDownView(position, convertView, parent) as TextView
                view.setPadding(8, 12, 8, 12)
                if (position == 0) {
                    view.setTextColor(ContextCompat.getColor(context, android.R.color.darker_gray))
                } else {
                    view.setTextColor(ContextCompat.getColor(context, android.R.color.black))
                }
                return view
            }

            override fun isEnabled(position: Int): Boolean {
                return position != 0
            }
        }

        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerActivity.adapter = adapter
        spinnerActivity.setSelection(0)
    }

    private fun setupListeners() {
        btnCalculate.setOnClickListener {
            if (validateInputs()) {
                calculateAndSaveKALORI()
            }
        }
    }

    private fun loadSavedData() {
        // Load saved data from SharedPreferences
        val savedName = sharedPreferences.getString("USER_NAME", "")
        val savedWeight = sharedPreferences.getFloat("WEIGHT", 0f)
        val savedHeight = sharedPreferences.getFloat("HEIGHT", 0f)
        val savedAge = sharedPreferences.getInt("AGE", 0)
        val savedActivityLevel = sharedPreferences.getInt("ACTIVITY_LEVEL", -1)
        val savedIsMale = sharedPreferences.getBoolean("IS_MALE", true)

        // Populate fields if data exists
        if (!savedName.isNullOrEmpty()) {
            etName.setText(savedName)
        }

        if (savedWeight > 0f) {
            etWeight.setText(savedWeight.toInt().toString())
        }

        if (savedHeight > 0f) {
            etHeight.setText(savedHeight.toInt().toString())
        }

        if (savedAge > 0) {
            etAge.setText(savedAge.toString())
        }

        // Set gender radio button
        if (savedIsMale) {
            radioGroupGender.check(R.id.radio_male)
        } else {
            radioGroupGender.check(R.id.radio_female)
        }

        // Set activity spinner (add 1 because position 0 is the hint)
        if (savedActivityLevel >= 0) {
            spinnerActivity.setSelection(savedActivityLevel + 1)
        }
    }

    private fun validateInputs(): Boolean {
        val nameInput = etName.text.toString()
        val weightInput = etWeight.text.toString()
        val heightInput = etHeight.text.toString()
        val ageInput = etAge.text.toString()

        return when {
            nameInput.isEmpty() || weightInput.isEmpty() ||
                    heightInput.isEmpty() || ageInput.isEmpty() -> {
                showToast("Please fill in all fields")
                false
            }
            spinnerActivity.selectedItemPosition == 0 -> {
                showToast("Silakan pilih aktivitas fisik")
                false
            }
            else -> true
        }
    }

    private fun calculateAndSaveKALORI() {
        try {
            val weight = etWeight.text.toString().toDouble()
            val height = etHeight.text.toString().toDouble() / 100
            val age = etAge.text.toString().toInt()
            val name = etName.text.toString()
            // Subtract 1 to account for hint item
            val activityLevel = spinnerActivity.selectedItemPosition - 1
            val isMale = radioGroupGender.checkedRadioButtonId == R.id.radio_male

            if (weight <= 0 || height <= 0 || age <= 0) {
                showToast("Please enter valid positive numbers")
                return
            }

            saveProfileData(name, activityLevel, isMale, age)
            showResult()
            requireActivity().supportFragmentManager.popBackStack()

        } catch (e: NumberFormatException) {
            showToast("Invalid input. Please enter numbers only.")
        }
    }

    private fun saveProfileData(
        name: String,
        activityLevel: Int,
        isMale: Boolean,
        age: Int
    ) {
        val height = etHeight.text.toString().toFloat()
        val weight = etWeight.text.toString().toFloat()

        sharedPreferences.edit()
            .putString("USER_NAME", name)
            .putInt("ACTIVITY_LEVEL", activityLevel)
            .putBoolean("IS_MALE", isMale)
            .putInt("AGE", age)
            .putFloat("HEIGHT", height)
            .putFloat("WEIGHT", weight)
            .apply()
    }

    private fun showResult() {
        tvResult.text = "Data profil berhasil disimpan"
    }

    private fun showToast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }
}