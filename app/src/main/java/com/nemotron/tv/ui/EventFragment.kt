package com.nemotron.tv.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.nemotron.tv.MainActivity
import com.nemotron.tv.R
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.repo.CategoryOrder
import com.nemotron.tv.data.repo.SourceManager
import com.nemotron.tv.databinding.FragmentEventBinding
import com.nemotron.tv.player.PlayerManager
import com.nemotron.tv.ui.adapters.EventAdapter
import kotlinx.coroutines.launch

/** Layar event (Section 6.5.4): grid kartu event dengan banner. */
class EventFragment : Fragment() {

    private var _binding: FragmentEventBinding? = null
    private val binding get() = _binding!!

    private lateinit var eventAdapter: EventAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentEventBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val activity = requireActivity() as MainActivity

        eventAdapter = EventAdapter(activity, emptyList(), ::onEventClick)
        val columns = if (activity.isTv()) 3 else 2
        binding.eventGrid.layoutManager = GridLayoutManager(activity, columns)
        binding.eventGrid.adapter = eventAdapter

        binding.btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                SourceManager.get(activity).channels.collect { channels ->
                    val events = channels.filter { c ->
                        CategoryOrder.isEventCategory(c.category)
                    }
                    eventAdapter.submit(events)
                }
            }
        }
    }

    private fun onEventClick(channel: Channel) {
        val activity = activity as? MainActivity ?: return
        if (channel.kind() == com.nemotron.tv.data.model.StreamKind.UNPLAYABLE) {
            // Item tidak tersedia: masuk alur standby saat diputar (Section 6.5.4)
            PlayerManager.play(activity, channel)
            activity.openPlayerFullscreen(channel)
            return
        }
        PlayerManager.play(activity, channel)
        activity.openPlayerFullscreen(channel)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
