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

package io.github.ajichama.citrusbrowser.legacy.settings.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import com.squareup.moshi.Moshi;

import java.util.ArrayList;

import io.github.ajichama.citrusbrowser.adblock.repository.abp.AbpDatabase;
import io.github.ajichama.citrusbrowser.adblock.service.AbpUpdateService;
import io.github.ajichama.citrusbrowser.core.utility.extensions.ContextExtensionsKt;
import io.github.ajichama.citrusbrowser.core.utility.log.Logger;
import io.github.ajichama.citrusbrowser.core.utility.storage.DocumentFileKt;
import io.github.ajichama.citrusbrowser.legacy.R;
import io.github.ajichama.citrusbrowser.legacy.action.manager.DefaultActions;
import io.github.ajichama.citrusbrowser.legacy.action.manager.HardButtonActionManager;
import io.github.ajichama.citrusbrowser.legacy.action.manager.LongPressActionManager;
import io.github.ajichama.citrusbrowser.legacy.action.manager.MenuActionManager;
import io.github.ajichama.citrusbrowser.legacy.action.manager.QuickControlActionManager;
import io.github.ajichama.citrusbrowser.legacy.action.manager.SoftButtonActionArrayManager;
import io.github.ajichama.citrusbrowser.legacy.action.manager.SoftButtonActionManager;
import io.github.ajichama.citrusbrowser.legacy.action.manager.TabActionManager;
import io.github.ajichama.citrusbrowser.legacy.action.manager.ToolbarActionManager;
import io.github.ajichama.citrusbrowser.legacy.toolbar.ToolbarManager;
import io.github.ajichama.citrusbrowser.legacy.useragent.UserAgentList;
import io.github.ajichama.citrusbrowser.legacy.useragent.UserAgentUpdaterKt;
import io.github.ajichama.citrusbrowser.legacy.webencode.WebTextEncode;
import io.github.ajichama.citrusbrowser.legacy.webencode.WebTextEncodeList;
import io.github.ajichama.citrusbrowser.search.model.provider.SearchSuggestProviders;
import io.github.ajichama.citrusbrowser.search.model.provider.SearchUrl;
import io.github.ajichama.citrusbrowser.search.repository.SearchUrlManager;
import io.github.ajichama.citrusbrowser.ui.BrowserApplication;
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs;
import io.github.ajichama.citrusbrowser.ui.utils.PackageUtils;

public class AppData {
    private static final int PREF_VERSION = 2;

    private static final String TAG = "AppData";

    public static void settingInitialValue(Context context, SharedPreferences shared_preference, Moshi moshi, AbpDatabase abpDatabase) {
        boolean modified = false;
        int lastLaunch = AppPrefs.lastLaunchVersion.get();
        if (LaunchUpgrade.isFirstLaunch(lastLaunch)) {
            Logger.d(TAG, "is first launch");


            if (!PackageUtils.isPermissionDerivedFromMyPackage(context,
                    ((BrowserApplication) context.getApplicationContext()).getPermissionAppSignature())) {
                throw new SecurityException("permission.myapp.signature is not derived from my package.");
            }

            // 登録がすでにある操作には足さない（#144）
            SoftButtonActionManager softBtnManager = SoftButtonActionManager.getInstance(context);
            DefaultActions.fill(softBtnManager);
            softBtnManager.save(context);

            SoftButtonActionArrayManager softBtnAryManager = SoftButtonActionArrayManager.getInstance(context);
            DefaultActions.fill(softBtnAryManager);
            softBtnAryManager.save(context);

            HardButtonActionManager hardBtnManager = HardButtonActionManager.getInstance(context);
            DefaultActions.fill(hardBtnManager);
            hardBtnManager.save(context);

            ToolbarActionManager toolbarManager = ToolbarActionManager.getInstance(context);
            DefaultActions.fill(toolbarManager);
            toolbarManager.save(context);

            QuickControlActionManager qcManager = QuickControlActionManager.getInstance(context);
            DefaultActions.fill(qcManager);
            qcManager.save(context);

            TabActionManager tabManager = TabActionManager.getInstance(context);
            DefaultActions.fill(tabManager);
            tabManager.save(context);

            MenuActionManager menuManager = MenuActionManager.getInstance(context);
            DefaultActions.fill(menuManager);
            menuManager.save(context);

            LongPressActionManager manager = LongPressActionManager.getInstance(context);
            DefaultActions.fill(manager);
            manager.save(context);

            AppPrefs.toolbar_progress.size.set(4);
            AppPrefs.toolbar_progress.visibility.setHideWhenEndLoading(true);
            AppPrefs.toolbar_custom1.size.set(42);
            AppPrefs.toolbar_custom1.location.set(ToolbarManager.LOCATION_BOTTOM);
            AppPrefs.toolbar_tab.visibility.setVisible(false);

            // 一覧も、保存したものがあれば残す（#144）
            UserAgentList uaList = new UserAgentList();
            uaList.read(context, moshi);
            if (uaList.isEmpty()) {
                UserAgentUpdaterKt.init(uaList);
                uaList.write(context, moshi);
            }

            WebTextEncodeList encodes = new WebTextEncodeList();
            encodes.read(context, moshi);
            if (encodes.isEmpty()) {
                encodes.add(new WebTextEncode("ISO-8859-1"));
                encodes.add(new WebTextEncode("UTF-8"));
                encodes.add(new WebTextEncode("UTF-16"));
                encodes.add(new WebTextEncode("Shift_JIS"));
                encodes.add(new WebTextEncode("EUC-JP"));
                encodes.add(new WebTextEncode("ISO-2022-JP"));
                encodes.write(context, moshi);
            }

            SearchUrlManager urlManager = new SearchUrlManager(context, moshi);
            if (urlManager.load().getItems().isEmpty()) {
                String[] urls = context.getResources().getStringArray(R.array.default_search_url);
                String[] titles = context.getResources().getStringArray(R.array.default_search_url_name);
                int[] colors = context.getResources().getIntArray(R.array.default_search_url_color);
                SearchSuggestProviders providers = new SearchSuggestProviders(0, 0, new ArrayList<>());

                for (int i = 0; i < urls.length; i++) {
                    providers.add(new SearchUrl(titles[i], urls[i], colors[i]));
                }

                urlManager.save(providers.toSettings());
                AppPrefs.search_url.set(providers.get(0).getUrl());
                AppPrefs.commit(context, AppPrefs.search_url);
            }

            AdBlockInitSupportKt.initAbpFilter(context, abpDatabase);
        }


        int prefVersionCode = AppPrefs.lastLaunchPrefVersion.get();

        if (LaunchUpgrade.runsLegacyUpgrade(lastLaunch, prefVersionCode, PREF_VERSION)) {
            //version up code
            if (LaunchUpgrade.resetsAdBlockFilters(lastLaunch)) {
                AdBlockInitSupportKt.initAbpFilter(context, abpDatabase);
                AdBlockInitSupportKt.disableCitrusList(abpDatabase);
            }

            if (LaunchUpgrade.updatesAllFilters(lastLaunch)) {
                AbpUpdateService.Companion.updateAll(context, true);
            }

            if (LaunchUpgrade.movesClassicDownloadFolder(lastLaunch)) {
                //noinspection deprecation
                String classicDownloadUri = "file://" + Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).getAbsolutePath();
                if (AppPrefs.download_folder.get().equals(classicDownloadUri)) {
                    AppPrefs.download_folder.set(DocumentFileKt.DEFAULT_DOWNLOAD_PATH);
                }
            }

            AppPrefs.lastLaunchPrefVersion.set(PREF_VERSION);
            modified = true;
        }

        int versionCode = (int) ContextExtensionsKt.getVersionCode(context);

        if (LaunchUpgrade.isNewerVersion(lastLaunch, versionCode)) {
            if (LaunchUpgrade.upgradesUserAgents(lastLaunch, versionCode)) {
                UserAgentList list = new UserAgentList();
                list.read(context, moshi);
                UserAgentUpdaterKt.upgrade(list);
                list.write(context, moshi);
            }

            AppPrefs.lastLaunchVersion.set(versionCode);
            modified = true;
        }

        if (modified) AppPrefs.commit(context);
    }

    public static boolean init(Context context, Moshi moshi, AbpDatabase abpDatabase) {
        AppPrefs.load(context);
        settingInitialValue(context, AppPrefs.getPreference(context), moshi, abpDatabase);
        io.github.ajichama.citrusbrowser.search.repository.SearchDefaults.migrateLegacyDefaults(context, moshi);
        io.github.ajichama.citrusbrowser.legacy.action.manager.LongPressMenuMigration.migrate(context);
        DefaultsMigration.migrate(context);
        return true;
    }
}
