package com.dicoding.sugree.adapter

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.dicoding.sugree.R
import com.dicoding.sugree.data.RiwayatItem
import com.dicoding.sugree.databinding.ItemRiwayatBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RiwayatAdapter : ListAdapter<RiwayatItem, RiwayatAdapter.ViewHolder>(DIFF_CALLBACK) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemRiwayatBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        holder.bind(item)
    }

    class ViewHolder(private val binding: ItemRiwayatBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: RiwayatItem) {
            binding.apply {
                Glide.with(itemView.context)
                    .load(Uri.parse(item.imageUri))
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .override(300, 300)
                    .centerCrop()
                    .transition(DrawableTransitionOptions.withCrossFade(100))
                    .error(R.drawable.ic_error_image)
                    .into(ivDrink)

                // Format nama minuman
                tvDrinkName.text = formatDrinkName(item.drinkName)
                
                // Tampilkan rekomendasi konsumsi maksimal
                tvSugarPer100ml.text = when {
                    item.maxVolumeML == 0 -> "Tidak direkomendasikan"
                    item.maxVolumeML == Int.MAX_VALUE -> "Tidak ada batasan"
                    else -> "Maks: ${item.maxVolumeML} ml"
                }
                
                // Tampilkan jam saja
                tvTimestamp.text = formatTimestamp(item.timestamp)
            }
        }
        
        private fun formatDrinkName(drinkName: String): String {
            return drinkName
                .replace("_", " ")
                .split(" ")
                .joinToString(" ") { word ->
                    word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                }
        }

        private fun formatTimestamp(timestamp: String): String {
            return try {
                // Hanya tampilkan jam (HH:mm)
                SimpleDateFormat("HH:mm", Locale.getDefault())
                    .format(Date(timestamp.toLong()))
            } catch (e: Exception) {
                timestamp
            }
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<RiwayatItem>() {
            override fun areItemsTheSame(oldItem: RiwayatItem, newItem: RiwayatItem): Boolean {
                return oldItem.timestamp == newItem.timestamp
            }

            override fun areContentsTheSame(oldItem: RiwayatItem, newItem: RiwayatItem): Boolean {
                return oldItem == newItem
            }
        }
    }
}