package com.nemotron.tv.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nemotron.tv.R
import com.nemotron.tv.databinding.ItemCategoryChipBinding

/** Chip kategori: pill border 1dp; aktif = background putih teks hitam (Section 6.4.1). */
class CategoryAdapter(
    private val categories: List<String>,
    private var selected: String,
    private val onClick: (String) -> Unit
) : RecyclerView.Adapter<CategoryAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemCategoryChipBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemCategoryChipBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun getItemCount(): Int = categories.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val category = categories[position]
        val text = holder.binding.root as TextView
        text.text = category
        text.isSelected = category == selected
        if (category == selected) {
            text.setTextColor(0xFF000000.toInt())
        } else {
            text.setTextColor(0xFFA3A3A3.toInt())
        }
        text.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) {
                selected = categories[pos]
                notifyDataSetChanged()
                onClick(categories[pos])
            }
        }
    }
}
