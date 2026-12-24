package io.github.ajichama.citrusbrowser.ui.app

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.IntentCompat
import io.github.ajichama.citrusbrowser.ui.R
import io.github.ajichama.citrusbrowser.ui.utils.PackageUtils

/** リンクを開けるほかのアプリをすべて並べて、選んだアプリで開く画面（#116）。 */
class OpenWithActivity : ThemeActivity() {
    private var dialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val query = IntentCompat.getParcelableExtra(intent, EXTRA_QUERY, Intent::class.java) ?: return finish()
        val browsers = PackageUtils.findOtherApps(this, Intent(Intent.ACTION_VIEW, Uri.fromParts("https", "", null)))
            .map { it.activityInfo.packageName }
        val apps = arrangeOpenWithApps(PackageUtils.findOtherApps(this, query).map {
            val activity = it.activityInfo
            OpenWithApp(it.loadLabel(packageManager).toString(), activity.packageName, activity.name,
                activity.packageName in browsers, it.loadIcon(packageManager))
        })
        dialog = AlertDialog.Builder(this)
            .setTitle(intent.getCharSequenceExtra(EXTRA_TITLE))
            .setAdapter(AppAdapter(this, apps)) { _, index -> open(query, apps[index]) }
            .setOnDismissListener { if (!isChangingConfigurations) finish() }
            .show()
    }

    override fun onDestroy() {
        dialog?.dismiss()
        super.onDestroy()
    }

    private fun open(query: Intent, app: OpenWithApp<Drawable>) {
        try {
            startActivity(Intent(query).setComponent(ComponentName(app.packageName, app.activityName)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.app_notfound, Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(this, R.string.app_notfound, Toast.LENGTH_SHORT).show()
        }
    }

    private class AppAdapter(context: Context, apps: List<OpenWithApp<Drawable>>) :
        ArrayAdapter<OpenWithApp<Drawable>>(context, androidx.appcompat.R.layout.select_dialog_item_material, apps) {
        private val density = context.resources.displayMetrics.density

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = super.getView(position, convertView, parent) as TextView
            val app = getItem(position)!!
            val size = (ICON_SIZE_DP * density).toInt()
            view.text = app.label
            view.compoundDrawablePadding = (ICON_PADDING_DP * density).toInt()
            app.icon.setBounds(0, 0, size, size)
            view.setCompoundDrawablesRelative(app.icon, null, null, null)
            return view
        }
    }

    companion object {
        private const val EXTRA_QUERY = "query"
        private const val EXTRA_TITLE = "title"
        private const val ICON_SIZE_DP = 36
        private const val ICON_PADDING_DP = 16

        fun createIntent(context: Context, query: Intent, title: CharSequence?): Intent =
            Intent(context, OpenWithActivity::class.java).putExtra(EXTRA_QUERY, query).putExtra(EXTRA_TITLE, title)
    }
}
