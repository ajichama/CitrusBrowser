/*
 * Copyright (C) 2026 CitrusBrowser contributors
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.ajichama.citrusbrowser.browser

/**
 * 1つのページで、返事を待つことがある処理を、足した順に1つずつ進める。
 * ユーザースクリプトの始まり・終わり・落ち着いた後を、囲まないスクリプト（@unwrap）の条件の返事を待つ間も、この順に保つために使う。
 * 待つものがなければ、足したその場で実行する。画面のスレッドだけで使う。
 */
internal class PageSteps {
    private val waiting = ArrayDeque<(done: () -> Unit) -> Unit>()
    private var isRunning = false

    /** false なら次のページへ移っている。遅れて届いた返事で、次のページに前のページの処理をしないために確かめる。 */
    var isOpen = true
        private set

    /** [step] は、終わったら渡された関数を呼ぶ。2回目からは何もしないので、返事が来ないときの打ち切りにも同じ関数を使える。 */
    fun add(step: (done: () -> Unit) -> Unit) {
        if (!isOpen) return
        waiting += step
        if (!isRunning) next()
    }

    /** 次のページへ移った。残りは実行しない。 */
    fun close() {
        isOpen = false
        waiting.clear()
    }

    private fun next() {
        val step = waiting.removeFirstOrNull()
        isRunning = step != null
        if (step == null) return
        var isDone = false
        step {
            if (!isDone) {
                isDone = true
                next()
            }
        }
    }
}
