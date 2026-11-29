package com.nemotron.tv.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.nemotron.tv.MainActivity
import com.nemotron.tv.R
import com.nemotron.tv.data.db.AppDatabase
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.repo.CategoryOrder
import com.nemotron.tv.data.repo.EpgRepository
import com.nemotron.tv.data.repo.LogoResolver
import com.nemotron.tv.data.repo.SourceManager
import com.nemotron.tv.databinding.FragmentHomeBinding
import com.nemotron.tv.player.PlayerManager
import com.nemotron.tv.ui.adapters.CategoryAdapter
import com.nemotron.tv.ui.adapters.ChannelAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Beranda (Section 6.5.2): player inline di atas, rail kategori, grid channel.
 * Portrait di HP; TV langsung landscape tanpa rotasi.
 */
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private lateinit var sourceManager: SourceManager
    private lateinit var channelAdapter: ChannelAdapter
    private lateinit var categoryAdapter: CategoryAdapter

    private var allChannels: List<Channel> = emptyList()
    private var categories: List<String> = emptyList()
    private var selectedCategory: String = "SEMUA"

    private var statusListener: ((String) -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val activity = requireActivity() as MainActivity
        sourceManager = SourceManager.get(activity)

        LogoResolver.loadIndex(activity)

        // Grid 2 kolom HP / 4 kolom TV
        val columns = if (activity.isTv()) 4 else 2
        channelAdapter = ChannelAdapter(activity, emptyList(), ::onChannelClick)
        binding.channelGrid.layoutManager = GridLayoutManager(activity, columns)
        binding.channelGrid.adapter = channelAdapter

        binding.categoryRail.layoutManager = LinearLayoutManager(activity, RecyclerView.HORIZONTAL, false)
        categoryAdapter = CategoryAdapter(emptyList(), selectedCategory, ::onCategoryClick)
        binding.categoryRail.adapter = categoryAdapter

        // Tombol atas
        binding.btnSearch.setOnClickListener { activity.openSearch() }
        binding.btnSettings.setOnClickListener { activity.openSettings() }
        binding.btnEvents.setOnClickListener { activity.openEvents() }

        // Pull to refresh: refresh sumber + EPG manual
        binding.swipeRefresh.setColorSchemeColors(0xFFFFFFFF.toInt())
        binding.swipeRefresh.setOnRefreshListener {
            viewLifecycleOwner.lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    try {
                        sourceManager.refreshAll()
                        EpgRepository.refresh(activity, com.nemotron.tv.data.SettingsStore.customEpgUrl)
                    } catch (e: Exception) {
                    }
                }
                binding.swipeRefresh.isRefreshing = false
            }
        }

        // Offline banner
        binding.offlineBanner.visibility = if (isOffline(activity)) View.VISIBLE else View.GONE

        // Observe daftar channel
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                sourceManager.channels.collect { channels ->
                    allChannels = channels
                    categories = buildCategories(channels)
                    categoryAdapter = CategoryAdapter(categories, selectedCategory, ::onCategoryClick)
                    binding.categoryRail.adapter = categoryAdapter
                    applyFilter()
                }
            }
        }

        // Status player untuk player inline
        statusListener = { status ->
            when (status) {
                "MENGHUBUNGKAN", "MENYAMBUNG ULANG 1/2", "MENYAMBUNG ULANG 2/2", "SIARAN BELUM TERSEDIA" -> {
                    // tampilan diatur oleh fragment pemutar fullscreen
                }
            }
        }
        PlayerManager.statusListeners.add(statusListener!!)

        // Pulihkan player inline bila ada stream hidup
        PlayerManager.player?.let { player ->
            binding.inlinePlayerView.player = player
        }
    }

    private fun buildCategories(channels: List<Channel>): List<String> {
        val cats = sourceManager.categoriesOf(channels)
        return listOf("SEMUA") + cats
    }

    private fun onCategoryClick(category: String) {
        selectedCategory = category
        applyFilter()
    }

    private fun applyFilter() {
        val filtered = when {
            selectedCategory == "SEMUA" -> allChannels
            selectedCategory == "FAVORIT" -> allChannels.filter { it.isFavoriteCategory() }
            else -> allChannels.filter { it.category.equals(selectedCategory, true) }
        }
        channelAdapter.submit(filtered)
    }

    private fun onChannelClick(channel: Channel) {
        val activity = activity as? MainActivity ?: return

        // Tambah recents
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                val db = AppDatabase.get(activity)
                db.recentDao().insert(com.nemotron.tv.data.model.Recent(channel.name, System.currentTimeMillis()))
                db.recentDao().trim()
            } catch (e: Exception) {
            }
        }

        // Tampilkan di player inline dulu (HP portrait), lalu fullscreen
        PlayerManager.play(activity, channel)
        binding.inlinePlayerView.player = PlayerManager.player

        // TV: langsung fullscreen. HP: fullscreen saat tombol expand / double tap
        if (activity.isTv()) {
            activity.openPlayerFullscreen(channel)
        } else {
            // Double-tap pada player inline untuk fullscreen
            binding.inlinePlayerView.setOnClickListener {
                activity.openPlayerFullscreen(channel)
            }
            // Load EPG untuk channel
            loadEpgNow(activity, channel)
        }
    }

    private fun loadEpgNow(activity: MainActivity, channel: Channel) {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val epgId = EpgRepository.channelIdFor(channel)
            val text = try {
                if (epgId != null) {
                    val now = System.currentTimeMillis()
                    val prog = AppDatabase.get(activity).epgDao().now(epgId, now)
                    prog?.let { "Sedang tayang: ${it.title}" }
                } else null
            } catch (e: Exception) {
                null
            }
            withContext(Dispatchers.Main) {
                binding.epgNowInline.visibility = if (text != null) View.VISIBLE else View.GONE
                text?.let { binding.epgNowInline.text = it }
            }
        }
    }

    private fun isOffline(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            false
        }
    }

    override fun onResume() {
        super.onResume()
        PlayerManager.player?.let { player ->
            if (_binding != null) binding.inlinePlayerView.player = player
        }
    }

    override fun onPause() {
        // Lepas view dari player agar bisa dipakai PlayerFragment
        if (_binding != null) binding.inlinePlayerView.player = null
        super.onPause()
    }

    override fun onDestroyView() {
        statusListener?.let { PlayerManager.statusListeners.remove(it) }
        _binding = null
        super.onDestroyView()
    }
}
