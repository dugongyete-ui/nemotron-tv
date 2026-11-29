package com.nemotron.tv.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.nemotron.tv.R
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.repo.LogoResolver
import com.nemotron.tv.databinding.ItemChannelBinding
import com.nemotron.tv.player.QualityBadge

/** Kartu channel grid: logo 16:9 area, nama, badge, titik LIVE (Section 6.4.2). */
class ChannelAdapter(
    private val context: android.content.Context,
    private var channels: List<Channel>,
    private val onClick: (Channel) -> Unit
) : RecyclerView.Adapter<ChannelAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemChannelBinding) : RecyclerView.ViewHolder(binding.root)

    fun submit(list: List<Channel>) {
        channels = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemChannelBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun getItemCount(): Int = channels.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val channel = channels[position]
        holder.binding.channelName.text = channel.name
        holder.binding.channelBadge.text = QualityBadge.of(channel)
        val logoUrl = LogoResolver.resolve(channel.name, channel.logoUrl)
        LogoResolver.loadInto(context, logoUrl, holder.binding.channelLogo, channel.name, holder.binding.channelPlaceholder)
        holder.binding.root.setOnClickListener { onClick(channel) }
    }
}
