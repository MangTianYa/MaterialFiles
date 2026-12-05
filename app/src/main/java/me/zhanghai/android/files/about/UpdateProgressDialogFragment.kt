/*
 * Copyright (c) 2026 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.about

import android.app.Dialog
import android.os.Bundle
import android.text.format.Formatter
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.UpdateProgressDialogBinding
import me.zhanghai.android.files.util.layoutInflater

class UpdateProgressDialogFragment : AppCompatDialogFragment() {
    private val viewModel: UpdateViewModel by activityViewModels()

    private lateinit var binding: UpdateProgressDialogBinding

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        binding = UpdateProgressDialogBinding.inflate(requireContext().layoutInflater)
        viewModel.state.observe(this, ::onStateChanged)
        return MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(R.string.update_downloading_title)
            .setView(binding.root)
            .setNegativeButton(android.R.string.cancel) { _, _ -> viewModel.cancel() }
            .create()
            .apply { setCanceledOnTouchOutside(false) }
    }

    private fun onStateChanged(state: UpdateViewModel.State) {
        when (state) {
            is UpdateViewModel.State.Checking -> {
                requireDialog().setTitle(R.string.update_checking)
                binding.progressBar.isIndeterminate = true
                binding.progressText.setText(R.string.update_checking)
            }
            is UpdateViewModel.State.Downloading -> {
                requireDialog().setTitle(R.string.update_downloading_title)
                val context = requireContext()
                val received = Formatter.formatShortFileSize(context, state.received)
                if (state.total > 0) {
                    val percent = (state.received * 100 / state.total).toInt()
                    binding.progressBar.isIndeterminate = false
                    binding.progressBar.progress = percent
                    binding.progressText.text = getString(
                        R.string.update_downloading_message_format, percent, received,
                        Formatter.formatShortFileSize(context, state.total)
                    )
                } else {
                    binding.progressBar.isIndeterminate = true
                    binding.progressText.text =
                        getString(R.string.update_downloading_unknown_size_format, received)
                }
            }
            else -> dismissAllowingStateLoss()
        }
    }

    companion object {
        const val TAG = "UpdateProgressDialogFragment"

        fun show(fragment: Fragment) {
            UpdateProgressDialogFragment().show(fragment.childFragmentManager, TAG)
        }
    }
}