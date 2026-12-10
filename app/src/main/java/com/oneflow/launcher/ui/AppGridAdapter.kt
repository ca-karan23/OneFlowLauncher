package com.oneflow.launcher.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.oneflow.launcher.data.AppInfo
import com.oneflow.launcher.data.FolderInfo
import com.oneflow.launcher.data.HomeItem
import com.oneflow.launcher.databinding.ItemAppIconBinding

class AppGridAdapter(
    private var items: List<HomeItem>,
    private var hideLabels: Boolean,
    private val onAppClick: (View, AppInfo) -> Unit,
    private val onAppLongClick: (View, AppInfo) -> Unit,
    private val onFolderClick: (View, FolderInfo) -> Unit
) : RecyclerView.Adapter<AppGridAdapter.Holder>() {

    inner class Holder(val binding: ItemAppIconBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemAppIconBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        SpringAnimator.attachOneUiPressEffect(holder.binding.root)
        holder.binding.tvLabel.visibility = if (hideLabels) View.GONE else View.VISIBLE

        when (item) {
            is HomeItem.App -> {
                holder.binding.ivIcon.setImageBitmap(item.info.icon)
                holder.binding.tvLabel.text = item.info.label
                holder.binding.root.setOnClickListener { onAppClick(holder.binding.ivIcon, item.info) }
                holder.binding.root.setOnLongClickListener {
                    onAppLongClick(holder.binding.root, item.info)
                    true
                }
            }
            is HomeItem.Folder -> {
                holder.binding.ivIcon.setImageBitmap(item.folder.previewBitmap)
                holder.binding.tvLabel.text = item.folder.title
                holder.binding.root.setOnClickListener { onFolderClick(holder.binding.ivIcon, item.folder) }
                holder.binding.root.setOnLongClickListener(null)
            }
        }
    }

    override fun getItemCount(): Int = items.size

    fun submitItems(newItems: List<HomeItem>, hideAppLabels: Boolean) {
        items = newItems
        hideLabels = hideAppLabels
        notifyDataSetChanged()
    }
}
