package com.oneflow.launcher.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.oneflow.launcher.data.AppInfo
import com.oneflow.launcher.data.FolderInfo
import com.oneflow.launcher.data.HomeItem
import com.oneflow.launcher.databinding.ItemHomePageBinding

class PagedGridAdapter(
    private var pages: List<List<HomeItem>>,
    private var columns: Int,
    private var hideLabels: Boolean,
    private val onAppClick: (View, AppInfo) -> Unit,
    private val onAppLongClick: (View, AppInfo) -> Unit,
    private val onFolderClick: (View, FolderInfo) -> Unit
) : RecyclerView.Adapter<PagedGridAdapter.PageHolder>() {

    inner class PageHolder(val binding: ItemHomePageBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageHolder {
        val binding = ItemHomePageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return PageHolder(binding)
    }

    override fun onBindViewHolder(holder: PageHolder, position: Int) {
        val rv = holder.binding.rvHomeGrid
        rv.layoutManager = GridLayoutManager(rv.context, columns)
        rv.adapter = AppGridAdapter(
            items = pages[position],
            hideLabels = hideLabels,
            onAppClick = onAppClick,
            onAppLongClick = onAppLongClick,
            onFolderClick = onFolderClick
        )
    }

    override fun getItemCount(): Int = pages.size

    fun update(newPages: List<List<HomeItem>>, newColumns: Int, hideAppLabels: Boolean) {
        pages = newPages
        columns = newColumns
        hideLabels = hideAppLabels
        notifyDataSetChanged()
    }
}
