package com.nemotron.tv.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.nemotron.tv.R
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.repo.LogoResolver
import com.nemotron.tv.databinding.ItemEventCardBinding

/** Kartu event: banner dari logo events, nama, tombol play (Section 6.4.3). */
class EventAdapter(
    private val context: android.content.Context,
    private var events: List<Channel>,
    private val onClick: (Channel) -> Unit
) : RecyclerView.Adapter<EventAdapter.ViewHolder>() {

    class ViewHolder(val binding: ItemEventCardBinding) : RecyclerView.ViewHolder(binding.root)

    fun submit(list: List<Channel>) {
        events = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemEventCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun getItemCount(): Int = events.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val channel = events[position]
        holder.binding.eventName.text = channel.name
        val unavailable = channel.kind() == com.nemotron.tv.data.model.StreamKind.UNPLAYABLE
        holder.binding.eventTime.text = if (unavailable) {
            holder.binding.root.context.getString(R.string.badge_unavailable)
        } else {
            holder.binding.root.context.getString(R.string.live_label)
        }
        val banner = LogoResolver.resolveEventBanner(channel.name)
            ?: LogoResolver.resolve(channel.name, channel.logoUrl)
        LogoResolver.loadInto(context, banner, holder.binding.eventBanner, channel.name, holder.binding.eventPlaceholder)
        holder.binding.root.setOnClickListener { onClick(channel) }
        holder.binding.eventPlay.setOnClickListener { onClick(channel) }
    }
}
