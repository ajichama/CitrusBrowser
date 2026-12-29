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

package io.github.ajichama.citrusbrowser.adblock.ui.original

import androidx.core.os.BundleCompat
import androidx.core.widget.doAfterTextChanged

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import io.github.ajichama.citrusbrowser.adblock.R
import io.github.ajichama.citrusbrowser.adblock.databinding.FragmentAdBlockImportBinding
import io.github.ajichama.citrusbrowser.adblock.filter.fastmatch.AdBlockDecoder
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlock


import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.*


class AdBlockImportFragment : Fragment() {

    private var listener: OnImportListener? = null

    private val viewModel by viewModels<AdBlockImportViewModel>()

    private var viewBinding: FragmentAdBlockImportBinding? = null

    private val binding: FragmentAdBlockImportBinding
        get() = viewBinding!!

    private lateinit var okCallback: () -> Unit

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        viewBinding = FragmentAdBlockImportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        viewBinding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val activity = activity ?: return
        val fragmentManager = parentFragmentManager
        val uri = arguments?.let { BundleCompat.getParcelable(it, ARG_URI, Uri::class.java) } ?: throw IllegalArgumentException()

        bindViews()
        viewModel.event.observe(viewLifecycleOwner, this::onButtonClick)

        // 大きなファイルを読み取っている間に作り直されたときは、読み取りをやめているので、もう一度押せるようにする。
        viewModel.isButtonEnable *= true

        var input: ByteArray? = null
        try {
            input = activity.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (e: IOException) {
            e.printStackTrace()
        } catch (e: SecurityException) {
            // 画面が作り直されるまでに、ファイルを読む許可がなくなっていることがある。
            e.printStackTrace()
        }

        if (input != null && input.size > EDITABLE_SIZE) {
            viewModel.text *= getString(R.string.adblock_file_large_mes)
            binding.editText.keyListener = null
            viewModel.isExclude *= false

            okCallback = {
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.text *= getString(R.string.now_loading)
                    viewModel.isButtonEnable *= false
                    val adBlocks = withContext(Dispatchers.Default) {
                        AdBlockDecoder.decode(Scanner(ByteArrayInputStream(input)), true)
                    }
                    // 裏に回っている間は画面を切り替えられないので、前面に戻るまで待つ。
                    viewLifecycleOwner.withStarted {
                        listener!!.onImport(adBlocks)
                        parentFragmentManager.popBackStack()
                    }
                }
            }
        } else {
            viewModel.text *= input?.toString(StandardCharsets.UTF_8) ?: ""

            okCallback = {
                val adBlocks = AdBlockDecoder.decode(viewModel.text.value, viewModel.isExclude.value)
                listener!!.onImport(adBlocks)
                fragmentManager.popBackStack()
            }
        }
    }

    private fun bindViews() {
        binding.apply {
            okButton.setOnClickListener { viewModel.onOkClick() }
            cancelButton.setOnClickListener { viewModel.onCancelClick() }
            excludeCheckBox.setOnCheckedChangeListener { _, isChecked ->
                if (viewModel.isExclude.value != isChecked) viewModel.isExclude *= isChecked
            }
            editText.doAfterTextChanged {
                val text = it?.toString() ?: ""
                if (viewModel.text.value != text) viewModel.text *= text
            }
        }
        viewModel.isButtonEnable.observe(viewLifecycleOwner) {
            binding.okButton.isEnabled = it
            binding.cancelButton.isEnabled = it
        }
        viewModel.isExclude.observe(viewLifecycleOwner) { binding.excludeCheckBox.isChecked = it }
        viewModel.text.observe(viewLifecycleOwner) {
            // 入力の途中で同じ文字を入れ直すと、カーソルが先頭へ戻る。
            if (binding.editText.text.toString() != it) binding.editText.setText(it)
        }
    }

    private fun onButtonClick(event: Int) {
        when (event) {
            AdBlockImportViewModel.EVENT_OK -> {
                okCallback()
            }
            AdBlockImportViewModel.EVENT_CANCEL -> {
                parentFragmentManager.popBackStack()
            }
        }
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        listener = activity as OnImportListener
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }

    interface OnImportListener {
        fun onImport(adBlocks: List<AdBlock>)
    }

    companion object {
        private const val ARG_URI = "uri"

        private const val EDITABLE_SIZE = 1024 * 1024

        operator fun invoke(uri: Uri): AdBlockImportFragment {
            return AdBlockImportFragment().apply {
                arguments = Bundle().apply {
                    putParcelable(ARG_URI, uri)
                }
            }
        }
    }
}
