/*
 * Copyright (c) 2026 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.about

import android.app.Dialog
import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.createViewIntent
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.startActivitySafe

class UpdateAvailableDialogFragment : AppCompatDialogFragment() {
    private val args by args<Args>()

    private val viewModel: UpdateViewModel by activityViewModels()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val release = args.release
        val notes = release.body.ifEmpty { release.name }
        return MaterialAlertDialogBuilder(requireContext(), theme)
            .setTitle(getString(R.string.update_available_title_format, release.tagName))
            .setMessage(
                getString(
                    R.string.update_available_message_format, currentVersionTag, release.tagName,
                    Formatter.formatShortFileSize(requireContext(), release.apkSize), notes
                )
            )
            .setPositiveButton(R.string.update_download_install) { _, _ ->
                viewModel.downloadUpdate(release)
            }
            .setNegativeButton(R.string.update_view_release) { _, _ ->
                startActivitySafe(Uri.parse(release.htmlUrl).createViewIntent())
            }
            .setNeutralButton(android.R.string.cancel, null)
            .create()
    }

    companion object {
        const val TAG = "UpdateAvailableDialogFragment"

        fun show(release: AppRelease, fragment: Fragment) {
            UpdateAvailableDialogFragment().putArgs(Args(release))
                .show(fragment.childFragmentManager, TAG)
        }
    }

    @Parcelize
    class Args(val release: AppRelease) : ParcelableArgs
}