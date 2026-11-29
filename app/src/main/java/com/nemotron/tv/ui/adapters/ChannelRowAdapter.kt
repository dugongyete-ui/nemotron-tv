package com.nemotron.tv.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.nemotron.tv.R
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.repo.LogoResolver
import com.nemotron.tv.databinding.ItemChannelRowBinding
import com.nemotron.tv.player.QualityBadge

/** Baris channel untuk panel daftar di player. */
class ChannelRowAdapter(
    private val context: android.content.Context,
    private var channels: List<Channel>,
    private val onClick: (Channel) -> Unit
) : RecyclerView.Adapter<ChannelRowAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemChannelRowBinding) : RecyclerView.ViewHolder(binding.root)

    fun submit(list: List<Channel>) {
        channels = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemChannelRowBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun getItemCount(): Int = channels.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val channel = channels[position]
        holder.binding.rowName.text = channel.name
        holder.binding.rowBadge.text = QualityBadge.of(channel)
        val logoUrl = LogoResolver.resolve(channel.name, channel.logoUrl)
        LogoResolver.loadInto(context, logoUrl, holder.binding.rowLogo, channel.name, holder.binding.rowPlaceholder)
        holder.binding.root.setOnClickListener { onClick(channel) }
    }
}
