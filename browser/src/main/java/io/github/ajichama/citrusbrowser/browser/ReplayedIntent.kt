/*
 * Copyright (C) 2026 CitrusBrowser contributors
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software distributed
 * under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR
 * CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 */

package io.github.ajichama.citrusbrowser.browser

import android.content.Intent

/**
 * 画面を作ったときの Intent が、前に処理したものをシステムが送り直したものか。
 *
 * Android 17 は、アプリを更新した後に、残っているタスクを最初の Intent で開き直す。
 * そのまま処理すると、前に開いたリンクや「新しいタブ」のタブがもう1つ増える。
 * 送り直しには [Intent.FLAG_ACTIVITY_CLEAR_TASK] が付き、extras は残らない。
 * リンクを開く入口と「新しいタブ」のショートカットは必ず extras を付けるので、取り違えない。
 */
internal fun isReplayedIntent(flags: Int, hasExtras: Boolean): Boolean =
    !hasExtras && flags and Intent.FLAG_ACTIVITY_CLEAR_TASK != 0
