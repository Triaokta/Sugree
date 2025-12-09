package com.dicoding.sugree

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dicoding.sugree.adapter.RiwayatAdapter
import com.dicoding.sugree.data.RiwayatItem
import com.dicoding.sugree.databinding.FragmentRiwayatBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RiwayatFragment : Fragment() {
    private var _binding: FragmentRiwayatBinding? = null
    private val binding get() = _binding!!
    private val adapter by lazy { RiwayatAdapter() }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRiwayatBinding.inflate(inflater, container, false)
        binding.root.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        loadRiwayat()
    }

    private fun setupRecyclerView() {
        with(binding.rvRiwayat) {
            layoutManager = LinearLayoutManager(context).apply {
                initialPrefetchItemCount = 3
                isItemPrefetchEnabled = true
            }
            adapter = this@RiwayatFragment.adapter
            setHasFixedSize(true)
            itemAnimator = null
            setItemViewCacheSize(10)
            setRecycledViewPool(RecyclerView.RecycledViewPool().apply {
                setMaxRecycledViews(0, 10)
            })
            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        recyclerView.invalidate()
                    }
                }
            })
        }
    }

    private fun loadRiwayat() {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val scanHistory = getScanHistory()
            withContext(Dispatchers.Main) {
                updateUI(scanHistory)
            }
        }
    }

    private fun getScanHistory(): List<RiwayatItem> {
        val sharedPrefs = requireContext().getSharedPreferences("SCAN_HISTORY", Context.MODE_PRIVATE)
        val oneDayAgo = System.currentTimeMillis() - (24 * 60 * 60 * 1000) // 1 hari dalam milliseconds
        
        android.util.Log.d("RiwayatFragment", "📂 Loading history, current time: ${System.currentTimeMillis()}")
        android.util.Log.d("RiwayatFragment", "📂 One day ago threshold: $oneDayAgo")
        android.util.Log.d("RiwayatFragment", "📂 Total entries in SharedPrefs: ${sharedPrefs.all.size}")
        
        // Hapus riwayat yang lebih dari 1 hari
        val editor = sharedPrefs.edit()
        var deletedCount = 0
        sharedPrefs.all.keys.forEach { key ->
            try {
                val timestamp = key.toLong()
                if (timestamp < oneDayAgo) {
                    editor.remove(key)
                    deletedCount++
                }
            } catch (e: Exception) {
                android.util.Log.e("RiwayatFragment", "❌ Invalid timestamp key: $key", e)
            }
        }
        editor.apply()
        android.util.Log.d("RiwayatFragment", "🗑️ Deleted $deletedCount old entries")
        
        val items = sharedPrefs.all
            .asSequence()
            .mapNotNull { entry ->
                try {
                    val timestamp = entry.key.toLong()
                    // Filter hanya riwayat hari ini (24 jam terakhir)
                    if (timestamp < oneDayAgo) {
                        android.util.Log.d("RiwayatFragment", "⏭️ Skipping old entry: ${entry.key}")
                        return@mapNotNull null
                    }
                    
                    val data = entry.value.toString().split("|")
                    android.util.Log.d("RiwayatFragment", "📝 Processing entry: ${entry.key}, data size: ${data.size}")
                    android.util.Log.d("RiwayatFragment", "📝 Data: ${entry.value}")
                    
                    if (data.size >= 5) {
                        // Format baru: imageUri|drinkName|sugarContent|confidence|maxVolumeML
                        val imageUri = data[0]
                        val drinkName = data[1]
                        val sugarContent = data[2]
                        val maxVolumeML = data[4].toIntOrNull() ?: 0
                        
                        android.util.Log.d("RiwayatFragment", "✅ Created item: $drinkName, maxVolume: $maxVolumeML ml")
                        
                        RiwayatItem(
                            imageUri = imageUri,
                            drinkName = drinkName,
                            sugarContent = sugarContent,
                            maxVolumeML = maxVolumeML,
                            timestamp = entry.key
                        )
                    } else if (data.size >= 3) {
                        // Format lama (backward compatibility): imageUri|drinkName|sugarContent
                        val imageUri = data[0]
                        val drinkName = data[1]
                        val sugarContent = data[2]
                        val maxVolumeML = 0 // Default untuk data lama
                        
                        android.util.Log.d("RiwayatFragment", "⚠️ Old format entry: $drinkName")
                        
                        RiwayatItem(
                            imageUri = imageUri,
                            drinkName = drinkName,
                            sugarContent = sugarContent,
                            maxVolumeML = maxVolumeML,
                            timestamp = entry.key
                        )
                    } else {
                        android.util.Log.w("RiwayatFragment", "⚠️ Invalid data format, size: ${data.size}")
                        null
                    }
                } catch (e: Exception) {
                    android.util.Log.e("RiwayatFragment", "❌ Error parsing entry: ${entry.key}", e)
                    null
                }
            }
            .sortedByDescending { it.timestamp }
            .toList()
            
        android.util.Log.d("RiwayatFragment", "📊 Total items loaded: ${items.size}")
        return items
    }

    private fun updateUI(scanHistory: List<RiwayatItem>) {
        if (view != null) {
            binding.tvEmpty.isVisible = scanHistory.isEmpty()
            binding.rvRiwayat.isVisible = scanHistory.isNotEmpty()
            adapter.submitList(scanHistory)
        }
    }

    override fun onDestroyView() {
        binding.rvRiwayat.adapter = null
        binding.rvRiwayat.clearOnScrollListeners()
        _binding = null
        super.onDestroyView()
    }
}