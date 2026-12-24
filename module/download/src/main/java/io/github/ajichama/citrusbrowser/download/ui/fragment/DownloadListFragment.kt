/*
 * Copyright (C) 2017-2021 Hazuki
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.ajichama.citrusbrowser.download.ui.fragment

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.ArrayMap
import android.view.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.ActionMode
import androidx.documentfile.provider.DocumentFile
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import ca.barrenechea.widget.recyclerview.decoration.StickyHeaderDecoration
import dagger.hilt.android.AndroidEntryPoint
import io.github.ajichama.citrusbrowser.core.utility.extensions.resolvePath
import io.github.ajichama.citrusbrowser.core.utility.storage.toDocumentFile
import io.github.ajichama.citrusbrowser.download.R
import io.github.ajichama.citrusbrowser.download.core.data.DownloadFileInfo
import io.github.ajichama.citrusbrowser.download.core.utils.checkFlag
import io.github.ajichama.citrusbrowser.download.core.utils.findTemporaryFile
import io.github.ajichama.citrusbrowser.download.core.utils.getFile
import io.github.ajichama.citrusbrowser.download.createFileOpenIntent
import io.github.ajichama.citrusbrowser.download.reDownload
import io.github.ajichama.citrusbrowser.download.startFileOpenActivity
import io.github.ajichama.citrusbrowser.download.repository.DownloadsDao
import io.github.ajichama.citrusbrowser.download.service.connection.ActivityClient
import io.github.ajichama.citrusbrowser.download.ui.DownloadCommandController
import io.github.ajichama.citrusbrowser.ui.ACTIVITY_MAIN_BROWSER
import io.github.ajichama.citrusbrowser.ui.BrowserApplication
import io.github.ajichama.citrusbrowser.ui.extensions.addCallback
import io.github.ajichama.citrusbrowser.ui.extensions.intentFor
import io.github.ajichama.citrusbrowser.ui.widget.longToast
import io.github.ajichama.citrusbrowser.ui.widget.recycler.DividerItemDecoration
import io.github.ajichama.citrusbrowser.ui.widget.recycler.LoadMoreListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class DownloadListFragment : Fragment(), ActivityClient.ActivityClientListener, OnRecyclerMenuListener, ActionMode.Callback {

    private var commandController: DownloadCommandController? = null
    private lateinit var adapter: DownloadListAdapter

    private var actionMode: ActionMode? = null

    @Inject
    lateinit var downloadsDao: DownloadsDao

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.recycler_view, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val activity = activity ?: return

        val recyclerView = view.findViewById<RecyclerView>(R.id.recyclerView)
        val layoutManager = LinearLayoutManager(activity)
        recyclerView.addOnScrollListener(object : LoadMoreListener(layoutManager) {
            override fun onLoadMore(current_page: Int) {
                adapter.loadMore()
            }
        })
        recyclerView.addItemDecoration(DividerItemDecoration(activity))
        recyclerView.layoutManager = layoutManager

        adapter = DownloadListAdapter(activity, viewLifecycleOwner, downloadsDao, this)
        val decoration = StickyHeaderDecoration(adapter)
        adapter.decoration = decoration
        recyclerView.addItemDecoration(decoration)
        recyclerView.adapter = adapter

        activity.onBackPressedDispatcher.addCallback(this) {
            return@addCallback if (adapter.isMultiSelectMode) {
                adapter.isMultiSelectMode = false
            } else {
                requireActivity().finish()
            }
        }
    }

    override fun onRecyclerItemClicked(v: View, position: Int) {
        val activity = activity ?: return

        val info = adapter[position]
        if (info.state == DownloadFileInfo.STATE_DOWNLOADED) {
            info.getFile(activity)?.let {
                try {
                    activity.startFileOpenActivity(createFileOpenIntent(activity, it.uri, info.mimeType, info.name))
                } catch (e: ActivityNotFoundException) {
                    activity.longToast(R.string.app_notfound)
                }
            }
        }
    }

    override fun onRecyclerItemLongClicked(v: View, position: Int) {
        if (adapter.isMultiSelectMode) {
            adapter.toggle(position)
        } else {
            (activity as AppCompatActivity).startSupportActionMode(this)
            adapter.isMultiSelectMode = true
            adapter.setSelect(position, true)
        }
    }

    override fun onCreateContextMenu(menu: Menu, position: Int) {
        val activity = activity ?: return

        val info = adapter[position]
        val file = info.getFile(activity)

        when (info.state) {
            DownloadFileInfo.STATE_DOWNLOADED -> if (file != null) {
                menu.add(R.string.open_file).setOnMenuItemClickListener {
                    try {
                        val filePath = file.uri.resolvePath(activity)
                        val uri = if (filePath != null) {
                            (activity.application as BrowserApplication).providerManager
                                    .downloadFileProvider.getUriFromPath(filePath)
                        } else {
                            file.uri
                        }
                        activity.startFileOpenActivity(createFileOpenIntent(activity, uri, info.mimeType, info.name))
                    } catch (e: ActivityNotFoundException) {
                        activity.longToast(R.string.app_notfound)
                    }
                    false
                }
            }
            DownloadFileInfo.STATE_DOWNLOADING -> {
                if (info.resumable) {
                    menu.add(R.string.pause_download).setOnMenuItemClickListener {
                        commandController?.pauseDownload(info.id)
                        false
                    }
                }
                menu.add(R.string.cancel_download).setOnMenuItemClickListener {
                    commandController?.cancelDownload(info.id)
                    false
                }
            }
        }

        if (info.checkFlag(DownloadFileInfo.STATE_PAUSED)) {
            menu.add(R.string.resume_download).setOnMenuItemClickListener {
                activity.reDownload(info.id)
                false
            }
        }

        menu.add(R.string.open_url).setOnMenuItemClickListener {
            startActivity(intentFor(ACTIVITY_MAIN_BROWSER, Intent.EXTRA_TEXT to info.url)
                    .apply { action = Intent.ACTION_VIEW })
            activity.finish()
            false
        }

        if (info.state != DownloadFileInfo.STATE_DOWNLOADING) {
            menu.add(R.string.clear_download).setOnMenuItemClickListener {
                deleteTemporaryFiles(listOf(info))
                GlobalScope.launch(Dispatchers.Main) {
                    downloadsDao.delete(info)
                }
                val index = adapter.indexOf(info)
                if (index >= 0) {
                    adapter.remove(index)
                }
                false
            }
        }

        if (info.state == DownloadFileInfo.STATE_DOWNLOADED && file != null) {
            menu.add(R.string.delete_download).setOnMenuItemClickListener {
                deleteFile(info)
                GlobalScope.launch(Dispatchers.Main) {
                    downloadsDao.delete(info)
                }
                val index = adapter.indexOf(info)
                if (index >= 0) {
                    adapter.remove(index)
                }
                false
            }
        }
    }

    /**
     * 一時停止したダウンロードを一覧から消すときに、途中のファイルも消す。残すと続きを取る手段がなく、同じ名前の
     * 保存がずっと別の名前に避けられる（#101）。失敗などの項目は、同じ名前の別の途中のファイルを消さないよう触らない。
     */
    private fun deleteTemporaryFiles(items: List<DownloadFileInfo>) {
        val context = requireContext().applicationContext
        val paused = items.filter { it.checkFlag(DownloadFileInfo.STATE_PAUSED) }
        if (paused.isEmpty()) return
        GlobalScope.launch(Dispatchers.IO) {
            paused.forEach {
                val root = it.root.toDocumentFile(context)
                if (root.isDirectory) root.findTemporaryFile(it.name)?.delete()
            }
        }
    }

    private fun deleteFile(info: DownloadFileInfo) {
        val file = info.root.toDocumentFile(requireContext())
        when {
            file.isFile -> file.delete()
            file.isDirectory -> file.findFile(info.name)?.delete()
        }
    }

    override fun onCancelMultiSelectMode() {
        actionMode?.finish()
    }

    override fun onSelectionStateChange(items: Int) {
        actionMode?.title = getString(R.string.accessibility_toolbar_multi_select, items)
    }

    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
        mode.menuInflater.inflate(R.menu.download_action_mode, menu)
        actionMode = mode
        return true
    }

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.delete -> {
                AlertDialog.Builder(activity)
                    .setTitle(R.string.confirm)
                    .setMessage(R.string.confirm_delete_download)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        val roots = ArrayMap<String, HashMap<String, DocumentFile>>()
                        val selectedItems = adapter.getSelectedItems()
                        val context = requireContext()
                        selectedItems.forEach {
                            val root = it.root.toDocumentFile(context)
                            if (root.isFile) {
                                root.delete()
                            } else if (root.isDirectory) {
                                var items = roots[it.root.toString()]
                                if (items == null) {
                                    val files = root.listFiles()
                                    items = HashMap(files.size)
                                    files.forEach { file ->
                                        file.name?.also { name -> items[name] = file }
                                    }
                                    roots[root.uri.toString()] = items
                                }
                                items[it.name]?.delete()
                            }
                        }
                        deleteTemporaryFiles(selectedItems)
                        GlobalScope.launch(Dispatchers.Main) {
                            downloadsDao.delete(selectedItems)
                            adapter.reload()
                        }

                        mode.finish()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
                true
            }
            R.id.deleteFromList -> {
                AlertDialog.Builder(activity)
                    .setTitle(R.string.confirm)
                    .setMessage(R.string.confirm_delete_download_list)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        val selectedItems = adapter.getSelectedItems()
                        deleteTemporaryFiles(selectedItems)
                        GlobalScope.launch(Dispatchers.Main) {
                            downloadsDao.delete(selectedItems)
                            adapter.reload()
                        }

                        mode.finish()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()

                true
            }
            else -> false
        }
    }

    override fun onDestroyActionMode(mode: ActionMode?) {
        adapter.isMultiSelectMode = false
        actionMode = null
    }

    override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?) = false

    override fun update(info: DownloadFileInfo) {
        adapter.update(info)
    }

    override fun getDownloadInfo(list: List<DownloadFileInfo>) {
        list.forEach(adapter::update)
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        commandController = activity as? DownloadCommandController
    }

    override fun onDetach() {
        super.onDetach()
        commandController = null
    }
}
