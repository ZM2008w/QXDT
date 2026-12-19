/*
 * Copyright (c) 2026 Jannis Scheibe <jannis@tadris.de>
 *
 * This file is part of FitoTrack
 *
 * FitoTrack is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     FitoTrack is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package de.tadris.fitness.util;

import android.content.Context;
import android.os.Build;

import androidx.core.content.pm.ShortcutManagerCompat;

/**
 * 不再创建桌面长按快捷方式（骑自行车、跑步、步行、远足郊游、轮滑等），
 * 启动时顺便清掉旧版本已经创建的动态快捷方式。
 */
public class ShortcutsUtils {

    private final Context context;

    public ShortcutsUtils(Context context) {
        this.context = context;
    }

    public void init() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) {
            return;
        }
        ShortcutManagerCompat.removeAllDynamicShortcuts(context);
    }
}
