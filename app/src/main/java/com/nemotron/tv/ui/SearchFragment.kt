package com.nemotron.tv.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.nemotron.tv.MainActivity
import com.nemotron.tv.R
import com.nemotron.tv.data.db.AppDatabase
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.databinding.FragmentSearchBinding
import com.nemotron.tv.player.PlayerManager
import com.nemotron.tv.ui.adapters.ChannelAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pencarian: filter nama + kategori (Section 6.5.5). */
class SearchFragment : Fragment() {

    private var _binding: FragmentSearchBinding? = null
    private val binding get() = _binding!!

    private lateinit var resultAdapter: ChannelAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSearchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val activity = requireActivity() as MainActivity

        resultAdapter = ChannelAdapter(activity, emptyList(), ::onChannelClick)
        binding.searchResults.layoutManager = GridLayoutManager(activity, if (activity.isTv()) 4 else 2)
        binding.searchResults.adapter = resultAdapter

        binding.btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.searchInput.setOnEditorActionListener { _, _, _ ->
            runSearch()
            true
        }
        binding.searchInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                runSearch()
            }
        })
    }

    private fun runSearch() {
        val activity = activity as? MainActivity ?: return
        val query = binding.searchInput.text.toString().trim()
        if (query.isEmpty()) {
            resultAdapter.submit(emptyList())
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            val results = try {
                AppDatabase.get(activity).channelDao().search(query.lowercase())
            } catch (e: Exception) {
                emptyList()
            }
            withContext(Dispatchers.Main) {
                resultAdapter.submit(results)
            }
        }
    }

    private fun onChannelClick(channel: Channel) {
        val activity = activity as? MainActivity ?: return
        PlayerManager.play(activity, channel)
        activity.openPlayerFullscreen(channel)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
