package com.nemotron.tv.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nemotron.tv.MainActivity
import com.nemotron.tv.R
import com.nemotron.tv.data.SettingsStore
import com.nemotron.tv.data.repo.XtreamClient
import com.nemotron.tv.databinding.FragmentXtreamLoginBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Login Xtream (Section 4.5): URL server, username, password + UJI KONEKSI. */
class XtreamLoginFragment : Fragment() {

    private var _binding: FragmentXtreamLoginBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentXtreamLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val activity = requireActivity() as MainActivity

        binding.btnBack.setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        binding.btnXtreamTest.setOnClickListener {
            val base = binding.inputXtreamUrl.text.toString().trim()
            val user = binding.inputXtreamUser.text.toString().trim()
            val pass = binding.inputXtreamPass.text.toString().trim()
            if (base.isEmpty() || (user.isEmpty() || pass.isEmpty())) {
                binding.xtreamStatus.text = getString(R.string.xtream_test_fail)
                return@setOnClickListener
            }
            binding.xtreamStatus.text = getString(R.string.loading)
            lifecycleScope.launch(Dispatchers.IO) {
                val result = XtreamClient.test(base, user, pass)
                withContext(Dispatchers.Main) {
                    binding.xtreamStatus.text = if (result != null) {
                        getString(R.string.xtream_test_ok, result.first, result.second)
                    } else {
                        getString(R.string.xtream_test_fail)
                    }
                }
            }
        }

        binding.btnXtreamSave.setOnClickListener {
            val base = binding.inputXtreamUrl.text.toString().trim()
            val user = binding.inputXtreamUser.text.toString().trim()
            val pass = binding.inputXtreamPass.text.toString().trim()
            val m3uUrl = binding.inputXtreamM3u.text.toString().trim()

            val creds = SettingsStore.getXtreamCredentials().toMutableList()
            if (base.isNotEmpty() && user.isNotEmpty()) {
                creds.removeAll { it.base == base && it.username == user }
                creds.add(SettingsStore.XtreamCredential(base, user, pass))
                SettingsStore.saveXtreamCredentials(creds)
            }
            if (m3uUrl.isNotEmpty()) {
                val urls = SettingsStore.customM3uUrls
                if (!urls.contains(m3uUrl)) {
                    urls.add(m3uUrl)
                    SettingsStore.customM3uUrls = urls
                }
            }
            binding.xtreamStatus.text = getString(R.string.xtream_saved)

            // Refresh sumber di background
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    SourceManagerRefresher.refresh(activity)
                } catch (e: Exception) {
                }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}

/** Helper refresh agar tidak import silang. */
object SourceManagerRefresher {
    suspend fun refresh(activity: MainActivity) {
        com.nemotron.tv.data.repo.SourceManager.get(activity).refreshAll()
    }
}
