package com.nemotron.tv.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nemotron.tv.MainActivity
import com.nemotron.tv.data.repo.SourceManager
import com.nemotron.tv.databinding.FragmentSplashBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Splash: wordmark + progress bar + status jaringan (Section 6.5.1).
 * Muat cache dulu, lalu refresh sumber di background, lanjut ke beranda.
 */
class SplashFragment : Fragment() {

    private var _binding: FragmentSplashBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSplashBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val activity = activity as? MainActivity ?: return
        val sourceManager = SourceManager.get(activity)

        lifecycleScope.launch {
            // 0. Cek update/kill switch saat app start (Section 4.10)
            val updateInfo = withContext(Dispatchers.IO) {
                try {
                    com.nemotron.tv.update.UpdateChecker.fetchAndStore()
                } catch (e: Exception) {
                    null
                }
            }
            val maintenanceShown = com.nemotron.tv.update.UpdateChecker.handle(activity, updateInfo)
            if (maintenanceShown) {
                return@launch
            }

            // 1. Muat cache Room lebih dulu
            sourceManager.loadCache()

            // 2. Refresh sumber dengan batas waktu
            val refreshed = withContext(Dispatchers.IO) {
                kotlinx.coroutines.runBlocking {
                    kotlinx.coroutines.withTimeoutOrNull(12_000) {
                        sourceManager.refreshAll()
                    }
                }
            }

            binding.splashStatus.text = if (refreshed.isNullOrEmpty()) {
                getString(com.nemotron.tv.R.string.splash_loading)
            } else {
                getString(com.nemotron.tv.R.string.splash_loading)
            }

            // 3. Lanjut ke beranda
            delay(400)
            activity.showHome()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
