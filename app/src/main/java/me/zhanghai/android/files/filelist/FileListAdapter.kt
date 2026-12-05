/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.content.res.ColorStateList
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePaddingRelative
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.load
import java8.nio.file.Path
import me.zhanghai.android.fastscroll.PopupTextProvider
import me.zhanghai.android.files.R
import me.zhanghai.android.files.coil.AppIconPackageName
import me.zhanghai.android.files.compat.foregroundCompat
import me.zhanghai.android.files.compat.getDrawableCompat
import me.zhanghai.android.files.compat.isSingleLineCompat
import me.zhanghai.android.files.databinding.FileItemGridBinding
import me.zhanghai.android.files.databinding.FileItemListBinding
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.fileSize
import me.zhanghai.android.files.file.formatShort
import me.zhanghai.android.files.file.iconRes
import me.zhanghai.android.files.file.isApk
import me.zhanghai.android.files.provider.archive.isArchivePath
import me.zhanghai.android.files.provider.common.PosixFileAttributes
import me.zhanghai.android.files.provider.common.isEncrypted
import me.zhanghai.android.files.provider.common.toModeString
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.ui.AnimatedListAdapter
import me.zhanghai.android.files.ui.CheckableForegroundLinearLayout
import me.zhanghai.android.files.ui.CheckableItemBackground
import me.zhanghai.android.files.util.dpToDimensionPixelSize
import me.zhanghai.android.files.util.getColorByAttr
import me.zhanghai.android.files.util.layoutInflater
import me.zhanghai.android.files.util.valueCompat
import java.util.Locale

class FileListAdapter(
    private val listener: Listener
) : AnimatedListAdapter<FileItem, FileListAdapter.ViewHolder>(CALLBACK), PopupTextProvider {
    private var isSearching = false

    var isDualPane = false

    private var directoryIconTint: ColorStateList? = null

    private lateinit var _viewType: FileViewType
    var viewType: FileViewType
        get() = _viewType
        set(value) {
            _viewType = value
            if (!isSearching) {
                super.replace(list, true)
            }
        }

    private lateinit var _sortOptions: FileSortOptions
    var sortOptions: FileSortOptions
        get() = _sortOptions
        set(value) {
            _sortOptions = value
            if (!isSearching) {
                val sortedList = list.sortedWith(value.createComparator())
                super.replace(sortedList, true)
                rebuildFilePositionMap()
            }
        }

    var pickOptions: PickOptions? = null
        set(value) {
            field = value
            notifyItemRangeChanged(0, itemCount, PAYLOAD_STATE_CHANGED)
        }

    private val selectedFiles = fileItemSetOf()

    private val filePositionMap = mutableMapOf<Path, Int>()

    private var slideAnchor: FileItem? = null

    private lateinit var _nameEllipsize: TextUtils.TruncateAt
    var nameEllipsize: TextUtils.TruncateAt
        get() = _nameEllipsize
        set(value) {
            _nameEllipsize = value
            notifyItemRangeChanged(0, itemCount, PAYLOAD_STATE_CHANGED)
        }

    fun replaceSelectedFiles(files: FileItemSet) {
        if (files.isEmpty()) {
            slideAnchor = null
        }
        val changedFiles = fileItemSetOf()
        val iterator = selectedFiles.iterator()
        while (iterator.hasNext()) {
            val file = iterator.next()
            if (file !in files) {
                iterator.remove()
                changedFiles.add(file)
            }
        }
        for (file in files) {
            if (file !in selectedFiles) {
                selectedFiles.add(file)
                changedFiles.add(file)
            }
        }
        for (file in changedFiles) {
            val position = filePositionMap[file.path]
            position?.let { notifyItemChanged(it, PAYLOAD_STATE_CHANGED) }
        }
    }

    private fun selectFile(file: FileItem) {
        if (!isFileSelectable(file)) {
            return
        }
        val selected = file in selectedFiles
        val pickOptions = pickOptions
        if (!selected && pickOptions != null && !pickOptions.allowMultiple) {
            listener.clearSelectedFiles()
        }
        listener.selectFile(file, !selected)
    }

    fun selectAllFiles() {
        val files = fileItemSetOf()
        for (index in 0..<itemCount) {
            val file = getItem(index)
            if (isFileSelectable(file)) {
                files.add(file)
            }
        }
        listener.selectFiles(files, true)
    }

    fun canSelectPosition(position: Int): Boolean =
        position in 0..<itemCount && isFileSelectable(getItem(position))

    fun toggleSelectionFromSwipe(position: Int) {
        if (position !in 0..<itemCount) {
            return
        }
        val file = getItem(position)
        if (!isFileSelectable(file)) {
            return
        }
        if (selectedFiles.isEmpty()) {
            listener.onMultiSelectStarted(showActionPanel = false)
        }
        val anchor = slideAnchor
        val anchorPosition = anchor?.let { filePositionMap[it.path] }
        if (anchor != null && anchor in selectedFiles && anchorPosition != null &&
            anchorPosition != position
        ) {
            selectRangeFromSlide(anchorPosition, position)
            slideAnchor = file
        } else {
            selectFile(file)
            slideAnchor = if (file in selectedFiles) file else null
        }
    }

    fun selectRangeFromSlide(fromPosition: Int, toPosition: Int) {
        val start = minOf(fromPosition, toPosition).coerceAtLeast(0)
        val end = maxOf(fromPosition, toPosition).coerceAtMost(itemCount - 1)
        if (start > end) {
            return
        }
        val files = fileItemSetOf()
        for (index in start..end) {
            val file = getItem(index)
            if (isFileSelectable(file)) {
                files.add(file)
            }
        }
        if (files.isEmpty()) {
            return
        }
        if (selectedFiles.isEmpty()) {
            listener.onMultiSelectStarted(showActionPanel = false)
        }
        listener.selectFiles(files, true)
    }

    fun invertSelection() {
        val files = fileItemSetOf()
        for (index in 0..<itemCount) {
            val file = getItem(index)
            if (isFileSelectable(file) && file !in selectedFiles) {
                files.add(file)
            }
        }
        listener.replaceSelectedFiles(files)
    }

    fun selectSameTypeFiles() {
        if (selectedFiles.isEmpty()) {
            return
        }
        val extensions = mutableSetOf<String>()
        var includeDirectories = false
        for (file in selectedFiles) {
            if (file.attributes.isDirectory) {
                includeDirectories = true
            } else {
                extensions.add(file.extension.lowercase())
            }
        }
        val files = fileItemSetOf()
        for (index in 0..<itemCount) {
            val file = getItem(index)
            if (!isFileSelectable(file)) {
                continue
            }
            val matches = if (file.attributes.isDirectory) {
                includeDirectories
            } else {
                file.extension.lowercase() in extensions
            }
            if (matches) {
                files.add(file)
            }
        }
        if (files.isNotEmpty()) {
            listener.selectFiles(files, true)
        }
    }

    private fun isFileSelectable(file: FileItem): Boolean {
        val pickOptions = pickOptions ?: return true
        return when (pickOptions.mode) {
            PickOptions.Mode.OPEN_FILE, PickOptions.Mode.CREATE_FILE ->
                !file.attributes.isDirectory &&
                    pickOptions.mimeTypes.any { it.match(file.mimeType) }
            PickOptions.Mode.OPEN_DIRECTORY -> file.attributes.isDirectory
        }
    }

    override fun clear() {
        super.clear()

        slideAnchor = null
        rebuildFilePositionMap()
    }

    @Deprecated("", ReplaceWith("replaceListAndSearching(list, searching)"))
    override fun replace(list: List<FileItem>, clear: Boolean) {
        throw UnsupportedOperationException()
    }

    fun replaceListAndIsSearching(list: List<FileItem>, isSearching: Boolean) {
        val clear = this.isSearching != isSearching
        this.isSearching = isSearching
        val sortedList = if (!isSearching) list.sortedWith(sortOptions.createComparator()) else list
        super.replace(sortedList, clear)
        rebuildFilePositionMap()
    }

    private fun rebuildFilePositionMap() {
        filePositionMap.clear()
        for (index in 0..<itemCount) {
            val file = getItem(index)
            filePositionMap[file.path] = index
        }
    }

    override fun getItemViewType(position: Int): Int = viewType.ordinal

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val viewType = FileViewType.entries[viewType]
        val inflater = parent.context.layoutInflater
        val holder = when (viewType) {
            FileViewType.LIST -> ViewHolder(FileItemListBinding.inflate(inflater, parent, false))
            FileViewType.GRID -> ViewHolder(FileItemGridBinding.inflate(inflater, parent, false))
        }
        val context = parent.context
        if (directoryIconTint == null) {
            directoryIconTint = ColorStateList.valueOf(
                context.getColorByAttr(androidx.appcompat.R.attr.colorPrimary)
            )
        }
        return holder.apply {
            itemLayout.apply {
                val itemContext = this.context
                foregroundCompat = itemContext.getDrawableCompat(
                    if (viewType == FileViewType.GRID) {
                        R.drawable.file_item_grid_foreground
                    } else {
                        R.drawable.file_item_list_foreground
                    }
                )
                background = CheckableItemBackground.create(
                    if (isDualPane) 2f else 3f, 14f, itemContext
                )
            }
            menuButton.isVisible = !isDualPane
            if (isDualPane && viewType == FileViewType.LIST) {
                applyDualPaneListDensity(this)
            }
            if (!isDualPane) {
                popupMenu = PopupMenu(menuButton.context, menuButton)
                    .apply { inflate(R.menu.file_item) }
                menuButton.setOnClickListener { popupMenu?.show() }
            }
        }
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        throw UnsupportedOperationException()
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int, payloads: List<Any>) {
        val file = getItem(position)
        val isDirectory = file.attributes.isDirectory
        val isEnabled = isFileSelectable(file) || isDirectory
        holder.itemLayout.isEnabled = isEnabled
        holder.menuButton.isEnabled = isEnabled
        val menu = holder.popupMenu?.menu
        val path = file.path
        val hasPickOptions = pickOptions != null
        val isReadOnly = path.fileSystem.isReadOnly
        menu?.findItem(R.id.action_cut)?.isVisible = !hasPickOptions && !isReadOnly
        menu?.findItem(R.id.action_copy)?.isVisible = !hasPickOptions
        val checked = file in selectedFiles
        holder.itemLayout.isChecked = checked
        holder.nameText.apply {
            if (isSingleLineCompat) {
                val nameEllipsize = nameEllipsize
                ellipsize = nameEllipsize
                isSelected = nameEllipsize == TextUtils.TruncateAt.MARQUEE
            }
        }
        if (payloads.isNotEmpty()) {
            updateCheckedVisuals(holder, checked)
            return
        }
        bindViewHolderAnimation(holder)
        holder.itemLayout.apply {
            setOnClickListener {
                if (selectedFiles.isEmpty()) {
                    listener.openFile(file)
                } else {
                    selectFile(file)
                }
            }
            setOnLongClickListener {
                if (selectedFiles.isEmpty()) {
                    listener.onMultiSelectStarted(showActionPanel = true)
                    selectFile(file)
                } else if (file in selectedFiles) {
                    if (isDualPane) {
                        listener.showSelectionActionMenu(file)
                    } else if (selectedFiles.size == 1 && holder.popupMenu != null) {
                        holder.popupMenu?.show()
                    } else {
                        listener.showSelectionActionMenu(file)
                    }
                } else {
                    listener.openFile(file)
                }
                true
            }
        }
        holder.iconLayout.setOnClickListener {
            if (selectedFiles.isEmpty()) {
                listener.onMultiSelectStarted(showActionPanel = false)
            }
            selectFile(file)
        }
        val iconRes = file.mimeType.iconRes
        holder.iconImage.apply {
            isVisible = true
            setImageResource(iconRes)
            ImageViewCompat.setImageTintList(this, if (isDirectory) directoryIconTint else null)
        }
        holder.directoryThumbnailImage?.isVisible = isDirectory
        holder.thumbnailOutlineView?.isVisible = !isDirectory
        val supportsThumbnail = file.supportsThumbnail
        val shouldLoadThumbnailIcon = supportsThumbnail && holder.thumbnailIconImage != null &&
            file.mimeType.isApk
        val attributes = file.attributes
        holder.thumbnailIconImage?.apply {
            dispose()
            isVisible = !isDirectory
            setImageResource(iconRes)
            if (shouldLoadThumbnailIcon) {
                load(path to attributes)
            }
        }
        holder.hasLoadedThumbnail = false
        holder.thumbnailImage.apply {
            dispose()
            setImageDrawable(null)
            val shouldLoadThumbnail = supportsThumbnail && !shouldLoadThumbnailIcon
            isVisible = shouldLoadThumbnail
            if (shouldLoadThumbnail) {
                load(path to attributes) {
                    listener { _, _ ->
                        holder.hasLoadedThumbnail = true
                        if (!holder.itemLayout.isChecked) {
                            val iconImage = holder.thumbnailIconImage ?: holder.iconImage
                            iconImage.isVisible = false
                            isVisible = true
                        }
                    }
                }
            }
        }
        val appDirectoryPackageName = file.appDirectoryPackageName
        val hasAppIconBadge = appDirectoryPackageName != null
        holder.hasAppIconBadge = hasAppIconBadge
        holder.appIconBadgeImage.apply {
            dispose()
            setImageDrawable(null)
            isVisible = hasAppIconBadge
            if (appDirectoryPackageName != null) {
                load(AppIconPackageName(appDirectoryPackageName))
            }
        }
        val badgeIconRes = if (file.attributesNoFollowLinks.isSymbolicLink) {
            if (file.isSymbolicLinkBroken) {
                R.drawable.error_badge_icon_18dp
            } else {
                R.drawable.symbolic_link_badge_icon_18dp
            }
        } else if (file.attributesNoFollowLinks.isEncrypted()) {
            R.drawable.encrypted_badge_icon_18dp
        } else {
            null
        }
        val hasBadge = badgeIconRes != null
        holder.hasStatusBadge = hasBadge
        holder.badgeImage.apply {
            isVisible = hasBadge
            if (badgeIconRes != null) {
                setImageResource(badgeIconRes)
            } else {
                setImageDrawable(null)
            }
        }
        updateCheckedVisuals(holder, checked)
        holder.nameText.text = file.name
        holder.descriptionText?.let { descriptionText ->
            val context = descriptionText.context
            val modeString = (attributes as? PosixFileAttributes)?.mode()?.toModeString()
            descriptionText.text = if (isDirectory) {
                modeString ?: attributes.lastModifiedTime().toInstant().formatShort(context)
            } else {
                val size = attributes.fileSize.formatHumanReadable(context)
                if (modeString != null) {
                    "$size $modeString"
                } else {
                    val lastModificationTime = attributes.lastModifiedTime().toInstant()
                        .formatShort(context)
                    val descriptionSeparator =
                        context.getString(R.string.file_item_description_separator)
                    listOf(lastModificationTime, size).joinToString(descriptionSeparator)
                }
            }
        }
        val isArchivePath = path.isArchivePath
        if (menu != null) {
            menu.findItem(R.id.action_copy)
                .setTitle(if (isArchivePath) R.string.file_item_action_extract else R.string.copy)
            menu.findItem(R.id.action_delete).isVisible = !isReadOnly
            menu.findItem(R.id.action_rename).isVisible = !isReadOnly
            menu.findItem(R.id.action_extract).isVisible = file.isArchiveFile
            menu.findItem(R.id.action_archive).isVisible = !isArchivePath
            menu.findItem(R.id.action_add_bookmark).isVisible = isDirectory
        }
        holder.popupMenu?.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.action_open_with -> {
                    listener.openFileWith(file)
                    true
                }
                R.id.action_cut -> {
                    listener.cutFile(file)
                    true
                }
                R.id.action_copy -> {
                    listener.copyFile(file)
                    true
                }
                R.id.action_delete -> {
                    listener.confirmDeleteFile(file)
                    true
                }
                R.id.action_rename -> {
                    listener.showRenameFileDialog(file)
                    true
                }
                R.id.action_extract -> {
                    listener.extractFile(file)
                    true
                }
                R.id.action_archive -> {
                    listener.showCreateArchiveDialog(file)
                    true
                }
                R.id.action_share -> {
                    listener.shareFile(file)
                    true
                }
                R.id.action_copy_path -> {
                    listener.copyPath(file)
                    true
                }
                R.id.action_add_bookmark -> {
                    listener.addBookmark(file)
                    true
                }
                R.id.action_create_shortcut -> {
                    listener.createShortcut(file)
                    true
                }
                R.id.action_properties -> {
                    listener.showPropertiesDialog(file)
                    true
                }
                else -> false
            }
        }
    }

    override fun getPopupText(view: View, position: Int): CharSequence {
        val file = getItem(position)
        return when (sortOptions.by) {
            FileSortOptions.By.NAME -> file.name.take(1).uppercase(Locale.getDefault())
            FileSortOptions.By.TYPE -> file.extension.uppercase(Locale.getDefault())
            FileSortOptions.By.SIZE -> file.attributes.fileSize.formatHumanReadable(view.context)
            FileSortOptions.By.LAST_MODIFIED ->
                file.attributes.lastModifiedTime().toInstant().formatShort(view.context)
        }
    }

    private fun applyDualPaneListDensity(holder: ViewHolder) {
        val context = holder.itemLayout.context
        holder.itemLayout.minimumHeight = context.dpToDimensionPixelSize(46)
        holder.itemLayout.updatePaddingRelative(
            start = context.dpToDimensionPixelSize(4),
            top = context.dpToDimensionPixelSize(4),
            end = context.dpToDimensionPixelSize(6),
            bottom = context.dpToDimensionPixelSize(4)
        )
        holder.iconLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            val size = context.dpToDimensionPixelSize(34)
            width = size
            height = size
            marginStart = context.dpToDimensionPixelSize(2)
            marginEnd = context.dpToDimensionPixelSize(6)
        }
        val iconSize = context.dpToDimensionPixelSize(24)
        holder.iconImage.updateLayoutParams {
            width = iconSize
            height = iconSize
        }
        val mediaSize = context.dpToDimensionPixelSize(28)
        holder.thumbnailImage.updateLayoutParams {
            width = mediaSize
            height = mediaSize
        }
        holder.checkedCircleImage?.updateLayoutParams {
            width = mediaSize
            height = mediaSize
        }
        val badgeSize = context.dpToDimensionPixelSize(14)
        holder.appIconBadgeImage.updateLayoutParams {
            width = badgeSize
            height = badgeSize
        }
        holder.badgeImage.updateLayoutParams {
            width = badgeSize
            height = badgeSize
        }
        holder.nameText.textSize = 13f
        holder.descriptionText?.textSize = 11f
    }

    private fun updateCheckedVisuals(holder: ViewHolder, checked: Boolean) {
        val checkedCircle = holder.checkedCircleImage ?: return
        checkedCircle.isVisible = checked
        if (checked) {
            holder.iconImage.isVisible = false
            holder.thumbnailImage.isVisible = false
            holder.appIconBadgeImage.isVisible = false
            holder.badgeImage.isVisible = false
        } else {
            holder.iconImage.isVisible = !holder.hasLoadedThumbnail
            holder.thumbnailImage.isVisible = holder.hasLoadedThumbnail
            holder.appIconBadgeImage.isVisible = holder.hasAppIconBadge
            holder.badgeImage.isVisible = holder.hasStatusBadge
        }
    }

    override val isAnimationEnabled: Boolean
        get() = Settings.FILE_LIST_ANIMATION.valueCompat

    companion object {
        private val PAYLOAD_STATE_CHANGED = Any()

        private val CALLBACK = object : DiffUtil.ItemCallback<FileItem>() {
            override fun areItemsTheSame(oldItem: FileItem, newItem: FileItem): Boolean =
                oldItem.path == newItem.path

            override fun areContentsTheSame(oldItem: FileItem, newItem: FileItem): Boolean =
                oldItem == newItem
        }
    }

    class ViewHolder private constructor(
        root: View,
        val itemLayout: CheckableForegroundLinearLayout,
        val iconLayout: View,
        val iconImage: ImageView,
        val directoryThumbnailImage: ImageView?,
        val thumbnailOutlineView: View?,
        val thumbnailIconImage: ImageView?,
        val thumbnailImage: ImageView,
        val appIconBadgeImage: ImageView,
        val badgeImage: ImageView,
        val checkedCircleImage: ImageView?,
        val nameText: TextView,
        val descriptionText: TextView?,
        val menuButton: ImageButton
    ) : RecyclerView.ViewHolder(root) {
        var hasLoadedThumbnail = false
        var hasAppIconBadge = false
        var hasStatusBadge = false

        constructor(binding: FileItemListBinding) : this(
            binding.root,
            binding.itemLayout,
            binding.iconLayout,
            binding.iconImage,
            null,
            null,
            null,
            binding.thumbnailImage,
            binding.appIconBadgeImage,
            binding.badgeImage,
            binding.checkedCircleImage,
            binding.nameText,
            binding.descriptionText,
            binding.menuButton
        )

        constructor(binding: FileItemGridBinding) : this(
            binding.root,
            binding.itemLayout,
            binding.iconLayout,
            binding.iconImage,
            binding.directoryThumbnailImage,
            binding.thumbnailOutlineView,
            binding.thumbnailIconImage,
            binding.thumbnailImage,
            binding.appIconBadgeImage,
            binding.badgeImage,
            null,
            binding.nameText,
            null,
            binding.menuButton
        )

        var popupMenu: PopupMenu? = null
    }

    interface Listener {
        fun clearSelectedFiles()
        fun onMultiSelectStarted(showActionPanel: Boolean) {}
        fun showSelectionActionMenu(file: FileItem) {}
        fun selectFile(file: FileItem, selected: Boolean)
        fun selectFiles(files: FileItemSet, selected: Boolean)
        fun replaceSelectedFiles(files: FileItemSet)
        fun openFile(file: FileItem)
        fun openFileWith(file: FileItem)
        fun cutFile(file: FileItem)
        fun copyFile(file: FileItem)
        fun confirmDeleteFile(file: FileItem)
        fun showRenameFileDialog(file: FileItem)
        fun extractFile(file: FileItem)
        fun showCreateArchiveDialog(file: FileItem)
        fun shareFile(file: FileItem)
        fun copyPath(file: FileItem)
        fun addBookmark(file: FileItem)
        fun createShortcut(file: FileItem)
        fun showPropertiesDialog(file: FileItem)
    }
}
