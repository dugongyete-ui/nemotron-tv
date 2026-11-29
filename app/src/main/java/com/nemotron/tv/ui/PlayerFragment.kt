package com.nemotron.tv.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.nemotron.tv.MainActivity
import com.nemotron.tv.data.model.Channel
import com.nemotron.tv.data.repo.EpgRepository
import com.nemotron.tv.data.repo.SourceManager
import com.nemotron.tv.databinding.FragmentPlayerBinding
import com.nemotron.tv.player.PlayerManager
import com.nemotron.tv.player.QualityBadge
import com.nemotron.tv.ui.adapters.ChannelRowAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Pemutar fullscreen (Section 6.5.3):
 * PlayerView penuh, overlay status, bar bawah, daftar channel collapsible.
 */
class PlayerFragment : Fragment() {

    private var _binding: FragmentPlayerBinding? = null
    private val binding get() = _binding!!

    private lateinit var listAdapter: ChannelRowAdapter
    private var overlayVisible = true
    private var statusListener: ((String) -> Unit)? = null

    private val autoHideRunnable = Runnable {
        setOverlayVisible(false)
    }

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPlayerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val activity = requireActivity() as MainActivity

        // Pasang player yang sudah jalan
        PlayerManager.player?.let { player ->
            binding.playerView.player = player
        }
        PlayerManager.currentChannel?.let { channel ->
            showChannelInfo(channel)
        }

        // Status
        statusListener = { status ->
            when (status) {
                "SIARAN BELUM TERSEDIA" -> {
                    binding.statusStrip.text = getString(com.nemotron.tv.R.string.status_unavailable)
                    binding.statusStrip.visibility = View.VISIBLE
                    showStandbyOverlay()
                }
                "LIVE" -> {
                    binding.statusStrip.visibility = View.GONE
                    hideStandbyOverlay()
                }
                else -> {
                    binding.statusStrip.text = status
                    binding.statusStrip.visibility = View.VISIBLE
                    hideStandbyOverlay()
                }
            }
        }
        PlayerManager.statusListeners.add(statusListener!!)

        // Daftar channel
        listAdapter = ChannelRowAdapter(activity, emptyList(), ::playChannel)
        binding.channelListPanel.layoutManager = LinearLayoutManager(activity)
        binding.channelListPanel.adapter = listAdapter
        lifecycleScope.launch {
            SourceManager.get(activity).channels.collect { channels ->
                listAdapter.submit(channels)
            }
        }

        // Tombol
        binding.btnPlayPause.setOnClickListener {
            if (PlayerManager.isPlaying()) {
                PlayerManager.pause()
                binding.btnPlayPause.setImageResource(com.nemotron.tv.R.drawable.ic_play)
            } else {
                PlayerManager.resume()
                binding.btnPlayPause.setImageResource(com.nemotron.tv.R.drawable.ic_pause)
            }
        }
        binding.btnServerSwitch.setOnClickListener {
            PlayerManager.switchToAlternative(activity)
        }
        binding.btnScale.setOnClickListener { cycleScale() }
        binding.btnPip.setOnClickListener { activity.enterPip() }
        binding.btnFullscreenToggle.setOnClickListener {
            // Kembali ke portrait: hancurkan fragment pemutar
            activity.exitFullscreenPlayer()
        }
        binding.btnToggleList.setOnClickListener {
            val panel = binding.channelListPanel
            panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }

        // Tap video: toggle overlay + auto-hide 4 detik
        binding.playerView.setOnClickListener {
            setOverlayVisible(!overlayVisible)
        }
        setOverlayVisible(true)
    }

    private fun showStandbyOverlay() {
        // Video standby ditampilkan di PlayerView, overlay teks di atasnya
        val activity = activity ?: return
        val standbyPlayer = com.nemotron.tv.player.StandbyManager.getLoopingPlayer(activity)
        if (standbyPlayer != null) {
            binding.playerView.player = standbyPlayer
            binding.standbyOverlay.visibility = View.VISIBLE
        } else {
            // Gagal total: panel teks di latar hitam
            binding.standbyOverlay.visibility = View.VISIBLE
        }
    }

    private fun hideStandbyOverlay() {
        binding.standbyOverlay.visibility = View.GONE
        val activity = activity ?: return
        if (_binding != null && PlayerManager.player != null) {
            binding.playerView.player = PlayerManager.player
        }
    }

    private fun playChannel(channel: Channel) {
        val activity = activity as? MainActivity ?: return
        PlayerManager.play(activity, channel)
        binding.playerView.player = PlayerManager.player
        showChannelInfo(channel)
    }

    private fun showChannelInfo(channel: Channel) {
        binding.playerChannelName.text = channel.name
        binding.playerChannelSub.text = "${channel.category} - ${QualityBadge.of(channel)}"
        loadEpg(channel)
    }

    private fun loadEpg(channel: Channel) {
        val activity = activity ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val text = try {
                val epgId = EpgRepository.channelIdFor(channel)
                if (epgId != null) {
                    val now = System.currentTimeMillis()
                    val dao = com.nemotron.tv.data.db.AppDatabase.get(activity).epgDao()
                    val nowProg = dao.now(epgId, now)
                    val nextProg = dao.next(epgId, now)
                    val sb = StringBuilder()
                    nowProg?.let {
                        sb.append("Sedang tayang: ${it.title} (${formatRange(it.startMs, it.endMs)})")
                    }
                    nextProg?.let {
                        if (sb.isNotEmpty()) sb.append(" - ")
                        sb.append("Berikutnya: ${it.title}")
                    }
                    sb.toString().ifBlank { null }
                } else null
            } catch (e: Exception) {
                null
            }
            withContext(Dispatchers.Main) {
                if (_binding != null) {
                    binding.playerChannelSub.text =
                        "${channel.category} - ${QualityBadge.of(channel)}" +
                            (text?.let { " - $it" } ?: "")
                }
            }
        }
    }

    private fun formatRange(startMs: Long, endMs: Long): String {
        val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
        return "${fmt.format(java.util.Date(startMs))}-${fmt.format(java.util.Date(endMs))}"
    }

    private fun cycleScale() {
        val playerView = binding.playerView
        val current = playerView.resizeMode
        playerView.resizeMode = when (current) {
            androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT ->
                androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL
            androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL ->
                androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
    }

    private fun setOverlayVisible(visible: Boolean) {
        overlayVisible = visible
        val vis = if (visible) View.VISIBLE else View.INVISIBLE
        binding.topBar.visibility = vis
        binding.bottomBar.visibility = vis
        mainHandler.removeCallbacks(autoHideRunnable)
        if (visible) {
            mainHandler.postDelayed(autoHideRunnable, 4000)
        }
    }

    override fun onResume() {
        super.onResume()
        PlayerManager.player?.let { player ->
            if (_binding != null && !PlayerManager.inStandby) binding.playerView.player = player
        }
    }

    override fun onPause() {
        if (_binding != null) binding.playerView.player = null
        super.onPause()
    }

    override fun onDestroyView() {
        mainHandler.removeCallbacks(autoHideRunnable)
        statusListener?.let { PlayerManager.statusListeners.remove(it) }
        _binding = null
        super.onDestroyView()
    }
}
