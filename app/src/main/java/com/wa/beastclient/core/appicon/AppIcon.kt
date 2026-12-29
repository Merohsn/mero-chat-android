package com.wa.beastclient.core.appicon

import android.content.ComponentName
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.wa.beastclient.R

/**
 * The launcher icons people can pick from (#675), in the order the picker shows them.
 *
 * Android only takes launcher icons that ship inside the APK, so each one is an
 * `<activity-alias>` in `AndroidManifest.xml` and exactly one of them is on at a time.
 *
 * Never rename or remove an [alias]: phones remember which one is on by that name.
 */
enum class AppIcon(
    private val alias: String,
    @StringRes val label: Int,
    @DrawableRes val background: Int,
    @DrawableRes val foreground: Int
) {
    /**
     * The default. It keeps the name of the old main activity, so Home screen icons and pinned
     * chats made before the picker existed still work.
     */
    CLASSIC(
        "com.wa.beastclient.MainActivity",
        R.string.app_icon_classic,
        R.drawable.ic_launcher_background,
        R.drawable.ic_launcher_foreground
    );

    fun component(context: Context): ComponentName = ComponentName(context.packageName, alias)
}
