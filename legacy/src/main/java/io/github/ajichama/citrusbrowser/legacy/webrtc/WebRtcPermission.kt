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

package io.github.ajichama.citrusbrowser.legacy.webrtc

import android.webkit.PermissionRequest
import io.github.ajichama.citrusbrowser.core.utility.extensions.permissions
import io.github.ajichama.citrusbrowser.core.utility.utils.ui
import io.github.ajichama.citrusbrowser.legacy.webrtc.core.PermissionState
import io.github.ajichama.citrusbrowser.legacy.webrtc.core.WebPermissions
import io.github.ajichama.citrusbrowser.legacy.webrtc.core.WebRtcRequest

class WebRtcPermission(private val permissionsDao: WebPermissionsDao) {

    private val sitePermissions = hashMapOf<String, WebPermissions>()

    /**
     * ページのカメラ・マイクの要求に答える。[isPrivate] はプライベートタブからの要求で、そのときは
     * 保存済みの選択を使わず、選んだ結果も保存しない（その要求にだけ効かせ、痕跡を残さない）。
     */
    fun requestPermission(permissionRequest: PermissionRequest, webRtcRequest: WebRtcRequest, isPrivate: Boolean = false) {
        ui {
            val host = permissionRequest.origin.host
            checkNotNull(host)
            val resources = permissionRequest.resources
            val permissions = permissionRequest.permissions
            if (isPrivate) {
                webRtcRequest.requestPagePermission(host, resources) { granted ->
                    ui {
                        if (granted && webRtcRequest.requestPermissions(permissions)) {
                            permissionRequest.grant(resources)
                        } else {
                            permissionRequest.deny()
                        }
                    }
                }
                return@ui
            }
            val site = sitePermissions[host]
                ?: permissionsDao.get(host)?.also { sitePermissions[host] = it }

            if (site?.match(resources) == true) {
                if (webRtcRequest.requestPermissions(permissions)) {
                    permissionRequest.grant(resources)
                } else {
                    permissionRequest.deny()
                }
            } else {
                if (site == null || site.needRequest(resources)) {
                    webRtcRequest.requestPagePermission(host, resources) { resGranted ->
                        if (resGranted) {
                            ui {
                                if (webRtcRequest.requestPermissions(permissions)) {
                                    val current = if (site != null) {
                                        site.grantAll(resources)
                                        site
                                    } else {
                                        val new = WebPermissions(host, resources)
                                        sitePermissions[host] = new
                                        new
                                    }

                                    permissionsDao.update(current)
                                    permissionRequest.grant(resources)
                                } else {
                                    permissionRequest.deny()
                                }
                            }
                        } else {
                            ui {
                                val current = if (site != null) {
                                    site.denyAll(resources)
                                    site
                                } else {
                                    val new = WebPermissions(host, resources, PermissionState.DENIED)
                                    sitePermissions[host] = new
                                    new
                                }

                                permissionsDao.update(current)
                                permissionRequest.deny()
                            }

                        }
                    }
                } else {
                    val result = site.resources
                    if (result.isEmpty()) {
                        permissionRequest.deny()
                    } else {
                        permissionRequest.grant(result)
                    }
                }
            }
        }
    }

    companion object {
        var instance: WebRtcPermission? = null

        fun getInstance(webPermissionsDao: WebPermissionsDao): WebRtcPermission {
            if (instance == null) {
                instance = WebRtcPermission(webPermissionsDao)
            }
            return instance!!
        }

        fun clearCache() {
            instance?.run { sitePermissions.clear() }
        }
    }
}
