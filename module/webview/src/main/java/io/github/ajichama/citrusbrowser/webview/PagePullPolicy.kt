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

package io.github.ajichama.citrusbrowser.webview

/**
 * 「引っ張って更新」を、ページが止めているか（#220）。
 *
 * WebView は、使われなかったスクロールを、ページの指定（overflow・overscroll-behavior）に関係なく知らせてくる。
 * ページ全体のスクロールを止めているページ（縦にはじいて次へ進むページなど）や、サイトが止めているページで
 * 更新を始めないように、ページ全体に効く指定を読む。
 */
internal object PagePullPolicy {
    /**
     * 指を置いた場所（表示の幅・高さに対する割合）で、止めているかを答えるスクリプト。
     *
     * overflow は html の指定、html に指定がなければ body の指定が、ページ全体に効く。overscroll-behavior は、
     * ページ全体への指定のほか、指を置いた場所を含む、中だけがスクロールする要素への指定も見る。
     *
     * その要素が、まだ上へスクロールできるかも見る。ページの中身が変わった直後は、要素が動くはずの操作でも、
     * ページ全体のスクロールの余りとして知らされることがあるため。
     */
    fun script(x: Float, y: Float): String = "(function(){try{" +
        "var h=getComputedStyle(document.documentElement),b=document.body&&getComputedStyle(document.body)," +
        "p=b&&h.overflowX==='visible'&&h.overflowY==='visible'?b:h,stops=function(s){return s.overscrollBehaviorY!=='auto'};" +
        "if(p.overflowY==='hidden'||p.overflowY==='clip'||stops(h)||stops(p))return true;" +
        "var v=window.visualViewport,l=v.offsetLeft+v.width*$x,t=v.offsetTop+v.height*$y,e=document.elementFromPoint(l,t),i;" +
        "while(e&&e.shadowRoot&&(i=e.shadowRoot.elementFromPoint(l,t))&&i!==e)e=i;" +
        "for(;e;e=e.parentElement||(e.getRootNode().host||null)){" +
        "var s=getComputedStyle(e);if(/auto|scroll|hidden/.test(s.overflowY)&&stops(s)||" +
        "/auto|scroll/.test(s.overflowY)&&e!==document.scrollingElement&&e.scrollTop>0)return true}" +
        "return false}catch(e){return false}})()"

    /** [script] の結果を読む。スクリプトを使わない設定などで読めなければ、止めていないと見なす。 */
    fun isBlocked(result: String?): Boolean = result == "true"
}
