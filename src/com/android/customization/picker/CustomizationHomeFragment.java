/*
 * Copyright (C) 2022 The AtigaOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.customization.picker;

import android.content.Context;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;

import com.android.customization.model.CustomizationManager;
import com.android.customization.model.CustomizationOption;
import com.android.customization.model.ResourceConstants;
import com.android.customization.model.clock.ClockManager;
import com.android.customization.model.grid.GridOptionsManager;
import com.android.customization.model.theme.ThemeManager;
import com.android.wallpaper.R;
import com.android.wallpaper.model.WallpaperInfo;
import com.android.wallpaper.module.CurrentWallpaperInfoFactory;
import com.android.wallpaper.module.InjectorProvider;

import java.util.Date;
import java.util.List;

/**
 * Home screen of the customization picker, showing a preview of the current look and
 * entries to each customization section.
 */
public class CustomizationHomeFragment extends Fragment implements TimeTicker.TimeListener {

    /** Implemented by the activity hosting this fragment. */
    public interface CustomizationHomeHost {
        boolean hasSection(@IdRes int id);

        void showSection(@IdRes int id);

        ThemeManager getThemeManager();

        ClockManager getClockManager();

        GridOptionsManager getGridOptionsManager();
    }

    public static CustomizationHomeFragment newInstance() {
        return new CustomizationHomeFragment();
    }

    private CustomizationHomeHost mHost;
    private ImageView mWallpaperPreview;
    private TextView mClockView;
    private Switch mThemedIconsToggle;
    private TimeTicker mTicker;
    private Context mTickerContext;
    private WallpaperInfo mHomeWallpaper;
    private boolean mPreviewLoaded;

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);
        mHost = (CustomizationHomeHost) context;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(
                R.layout.fragment_customization_home, container, /* attachToRoot */ false);
        mWallpaperPreview = view.findViewById(R.id.home_preview_wallpaper);
        mClockView = view.findViewById(R.id.home_preview_clock);
        mThemedIconsToggle = view.findViewById(R.id.themed_icons_toggle);
        mThemedIconsToggle.setOnCheckedChangeListener(this::onThemedIconsCheckedChanged);
        mPreviewLoaded = false;

        mWallpaperPreview.addOnLayoutChangeListener(
                (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                    int width = right - left;
                    int height = bottom - top;
                    if (width > 0 && height > 0) {
                        decodeWallpaperPreview(width, height);
                    }
                });
        return view;
    }

    private void bindEntries(View root) {
        if (root == null) {
            return;
        }
        bindEntry(root, R.id.entry_wallpaper, R.id.nav_wallpaper, R.string.wallpaper_title,
                R.string.section_wallpaper_summary, R.drawable.ic_nav_wallpaper);
        bindEntry(root, R.id.entry_theme, R.id.nav_theme, R.string.theme_title,
                R.string.section_style_summary, R.drawable.ic_nav_theme);
        bindEntry(root, R.id.entry_clock, R.id.nav_clock, R.string.clock_title,
                R.string.section_clock_summary, R.drawable.ic_nav_clock);
        bindEntry(root, R.id.entry_grid, R.id.nav_grid, R.string.grid_title,
                R.string.section_grid_summary, R.drawable.ic_nav_grid);
    }

    private void bindEntry(View root, @IdRes int entryId, @IdRes int sectionId,
            @StringRes int titleRes, @StringRes int summaryRes, @DrawableRes int iconRes) {
        View entry = root.findViewById(entryId);
        if (entry == null) {
            return;
        }
        ((TextView) entry.findViewById(R.id.entry_title)).setText(titleRes);
        ((TextView) entry.findViewById(R.id.entry_subtitle)).setText(summaryRes);
        ((ImageView) entry.findViewById(R.id.entry_icon)).setImageResource(iconRes);

        boolean available = mHost.hasSection(sectionId);
        entry.setVisibility(available ? View.VISIBLE : View.GONE);
        if (available) {
            entry.setOnClickListener(v -> mHost.showSection(sectionId));
        }
    }

    private void loadWallpaperPreview() {
        CurrentWallpaperInfoFactory factory = InjectorProvider.getInjector()
                .getCurrentWallpaperFactory(getContext().getApplicationContext());
        factory.createCurrentWallpaperInfos((homeWallpaper, lockWallpaper, presentationMode) -> {
            mHomeWallpaper = homeWallpaper;
            if (mWallpaperPreview != null && mWallpaperPreview.getWidth() > 0
                    && mWallpaperPreview.getHeight() > 0) {
                decodeWallpaperPreview(mWallpaperPreview.getWidth(),
                        mWallpaperPreview.getHeight());
            }
        }, false);
    }

    private void decodeWallpaperPreview(int width, int height) {
        if (mHomeWallpaper == null || getContext() == null || mPreviewLoaded) {
            return;
        }
        int targetWidth = width > 0 ? width : 600;
        int targetHeight = height > 0 ? height : 400;
        mHomeWallpaper.getThumbAsset(getContext()).decodeBitmap(targetWidth, targetHeight,
                bitmap -> {
                    if (bitmap != null && getContext() != null) {
                        mPreviewLoaded = true;
                        mWallpaperPreview.setImageDrawable(
                                new BitmapDrawable(getResources(), bitmap));
                    }
                });
    }

    private void loadActiveSubtitles() {
        ThemeManager themeManager = mHost.getThemeManager();
        if (themeManager != null) {
            themeManager.fetchOptions(options -> {
                String title = findActiveTitle(options, themeManager);
                if (title != null) {
                    setEntrySubtitle(R.id.entry_theme, title);
                }
            }, false);
        }

        ClockManager clockManager = mHost.getClockManager();
        if (clockManager != null) {
            clockManager.fetchOptions(options -> {
                String title = findActiveTitle(options, clockManager);
                if (title != null) {
                    setEntrySubtitle(R.id.entry_clock, title);
                }
            }, false);
        }

        GridOptionsManager gridManager = mHost.getGridOptionsManager();
        if (gridManager != null) {
            gridManager.fetchOptions(options -> {
                String title = findActiveTitle(options, gridManager);
                if (title != null) {
                    setEntrySubtitle(R.id.entry_grid, title);
                }
            }, false);
        }
    }

    private <T extends CustomizationOption<T>> String findActiveTitle(List<T> options,
            CustomizationManager<T> manager) {
        if (options == null) {
            return null;
        }
        for (T option : options) {
            if (option.isActive(manager)) {
                return option.getTitle();
            }
        }
        return null;
    }

    private void setEntrySubtitle(@IdRes int entryId, String subtitle) {
        View view = getView();
        if (view == null) {
            return;
        }
        View entry = view.findViewById(entryId);
        if (entry == null) {
            return;
        }
        ((TextView) entry.findViewById(R.id.entry_subtitle)).setText(subtitle);
    }

    private void updateClock() {
        if (mClockView == null || getContext() == null) {
            return;
        }
        mClockView.setText(DateFormat.getTimeFormat(getContext()).format(new Date()));
    }

    private void onThemedIconsCheckedChanged(CompoundButton button, boolean checked) {
        if (getContext() == null) {
            return;
        }
        Settings.Secure.putInt(getContext().getContentResolver(),
                ResourceConstants.THEMED_ICON_KEY, checked ? 1 : 0);
    }

    @Override
    public void onResume() {
        super.onResume();
        View view = getView();
        bindEntries(view);
        loadActiveSubtitles();
        loadWallpaperPreview();
        if (mThemedIconsToggle != null && getContext() != null) {
            mThemedIconsToggle.setOnCheckedChangeListener(null);
            mThemedIconsToggle.setChecked(Settings.Secure.getInt(
                    getContext().getContentResolver(), ResourceConstants.THEMED_ICON_KEY, 0) != 0);
            mThemedIconsToggle.setOnCheckedChangeListener(this::onThemedIconsCheckedChanged);
        }
        mTickerContext = getContext().getApplicationContext();
        mTicker = TimeTicker.registerNewReceiver(mTickerContext, this);
        updateClock();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (mTicker != null && mTickerContext != null) {
            mTickerContext.unregisterReceiver(mTicker);
        }
        mTicker = null;
        mTickerContext = null;
    }

    @Override
    public void onCurrentTimeChanged() {
        updateClock();
    }
}
