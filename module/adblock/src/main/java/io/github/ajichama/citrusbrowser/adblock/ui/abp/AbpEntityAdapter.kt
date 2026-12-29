/*
 * Copyright (C) 2017-2019 Hazuki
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

package io.github.ajichama.citrusbrowser.adblock.ui.abp

import android.content.Context
import android.text.format.DateUtils.*
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import io.github.ajichama.citrusbrowser.adblock.R
import io.github.ajichama.citrusbrowser.adblock.repository.abp.AbpEntity
import io.github.ajichama.citrusbrowser.adblock.service.AbpUpdateProgress
import io.github.ajichama.citrusbrowser.adblock.service.AbpUpdateProgress.Stage
import io.github.ajichama.citrusbrowser.ui.widget.recycler.OnRecyclerListener


class AbpEntityAdapter(private val context: Context, val items: MutableList<AbpEntity>, private val listener: OnRecyclerListener) : RecyclerView.Adapter<AbpEntityAdapter.Holder>() {

    /** 更新の進み具合。変わった行だけを表示し直す。 */
    internal var progress = AbpUpdateProgress.State()
        set(value) {
            val before = field
            field = value
            items.forEachIndexed { index, item ->
                // 印（payload）を渡して、行を作り直す点滅を出さない。
                if (before.stageOf(item.entityId) != value.stageOf(item.entityId)) notifyItemChanged(index, value)
            }
        }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]

        holder.title.text = item.title ?: item.url
        // 待っている間に無効にした購読は更新しないので、有効なものだけに出す。
        val stage = if (item.enabled) progress.stageOf(item.entityId) else Stage.Idle
        holder.update.text = when {
            stage == Stage.Running -> context.getString(R.string.abp_update_running)
            stage == Stage.Waiting -> context.getString(R.string.abp_update_waiting)
            item.lastLocalUpdate > 0 -> context.getString(R.string.last_update,
                    getRelativeTimeSpanString(item.lastLocalUpdate,
                            System.currentTimeMillis(), MINUTE_IN_MILLIS, FORMAT_NUMERIC_DATE))
            else -> context.getString(R.string.unknown)
        }
        holder.enable.isChecked = item.enabled
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        return Holder(LayoutInflater.from(context).inflate(R.layout.abp_list_item, parent, false), listener)
    }


    class Holder(view: View, listener: OnRecyclerListener) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.titleTextView)
        val update: TextView = view.findViewById(R.id.lastUpdateTextView)
        val enable: CheckBox = view.findViewById(R.id.enableCheckBox)

        init {
            view.setOnClickListener { listener.onRecyclerItemClicked(view, adapterPosition) }
            view.setOnLongClickListener { listener.onRecyclerItemLongClicked(view, adapterPosition) }
        }
    }
}