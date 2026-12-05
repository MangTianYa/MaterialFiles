/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.about

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.AboutFragmentBinding
import me.zhanghai.android.files.file.fileProviderUri
import me.zhanghai.android.files.ui.LicensesDialogFragment
import me.zhanghai.android.files.util.createInstallPackageIntent
import me.zhanghai.android.files.util.createViewIntent
import me.zhanghai.android.files.util.showToast
import me.zhanghai.android.files.util.startActivitySafe
import java.io.File
import java8.nio.file.Paths

class AboutFragment : Fragment() {
    private lateinit var binding: AboutFragmentBinding

    private val viewModel: UpdateViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View =
        AboutFragmentBinding.inflate(inflater, container, false)
            .also { binding = it }
            .root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val activity = requireActivity() as AppCompatActivity
        activity.setSupportActionBar(binding.toolbar)
        activity.supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        binding.checkUpdateLayout.setOnClickListener { viewModel.checkForUpdate() }
        binding.gitHubLayout.setOnClickListener { startActivitySafe(GITHUB_URI.createViewIntent()) }
        binding.licensesLayout.setOnClickListener { LicensesDialogFragment.show(this) }
        binding.authorGitHubLayout.setOnClickListener {
            startActivitySafe(AUTHOR_GITHUB_URI.createViewIntent())
        }
        binding.upstreamLayout.setOnClickListener {
            startActivitySafe(UPSTREAM_URI.createViewIntent())
        }
        viewModel.state.observe(viewLifecycleOwner, ::onUpdateStateChanged)
    }

    private fun onUpdateStateChanged(state: UpdateViewModel.State) {
        when (state) {
            is UpdateViewModel.State.Checking, is UpdateViewModel.State.Downloading -> {
                if (childFragmentManager.findFragmentByTag(UpdateProgressDialogFragment.TAG) == null) {
                    UpdateProgressDialogFragment.show(this)
                }
            }
            is UpdateViewModel.State.Available -> {
                viewModel.reset()
                if (childFragmentManager.findFragmentByTag(UpdateAvailableDialogFragment.TAG) == null) {
                    UpdateAvailableDialogFragment.show(state.release, this)
                }
            }
            is UpdateViewModel.State.UpToDate -> {
                viewModel.reset()
                showToast(getString(R.string.update_up_to_date_format, state.version))
            }
            is UpdateViewModel.State.Downloaded -> {
                viewModel.reset()
                installUpdate(state.file)
            }
            is UpdateViewModel.State.Failed -> {
                viewModel.reset()
                showToast(getString(R.string.update_failed_format, state.message))
            }
            is UpdateViewModel.State.Idle -> {}
        }
    }

    private fun installUpdate(file: File) {
        val context = requireContext()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            MaterialAlertDialogBuilder(context)
                .setTitle(R.string.update_install_permission_title)
                .setMessage(R.string.update_install_permission_message)
                .setPositiveButton(R.string.update_install_permission_settings) { _, _ ->
                    startActivitySafe(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
            return
        }
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Paths.get(file.absolutePath).fileProviderUri
        } else {
            // PackageInstaller only supports file URI before N.
            Uri.fromFile(file)
        }
        startActivitySafe(uri.createInstallPackageIntent())
    }

    companion object {
        private val GITHUB_URI = Uri.parse("https://github.com/MangTianYa/MaterialFiles")
        private val AUTHOR_GITHUB_URI = Uri.parse("https://github.com/MangTianYa")
        private val UPSTREAM_URI = Uri.parse("https://github.com/zhanghai/MaterialFiles")
    }
}