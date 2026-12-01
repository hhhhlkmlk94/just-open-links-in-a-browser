/*
 * just open links in a browser - sends links to a real browser
 * instead of an in-app one.
 * Copyright (C) 2026 Rastislav Papp
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.rastislavpapp.justopenlinksinabrowser

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import io.github.rastislavpapp.justopenlinksinabrowser.databinding.DialogBrowserChooserBinding
import io.github.rastislavpapp.justopenlinksinabrowser.databinding.RowBrowserChoiceBinding

/**
 * Rebuilds each incoming web link as a bare ACTION_VIEW intent, dropping the
 * in-app browser extras the calling app attached, and either hands it directly
 * to a configured browser or asks the user which installed browser to use.
 */
class RedirectActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val action = intent?.action
        if (action == Intent.ACTION_SEND || action == Intent.ACTION_SENDTO) {
            handleSharedText()
            return
        }

        val uri: Uri? = intent?.data
        if (uri == null) {
            handleDirectLaunch()
            return
        }

        handleUri(uri)
    }

    private fun handleSharedText() {
        val sharedText = intent?.getCharSequenceExtra(Intent.EXTRA_TEXT)
            ?: intent?.getStringExtra(Intent.EXTRA_TEXT)
        val urls = UrlExtractor.extractHttpUrls(sharedText)
        when {
            urls.isEmpty() -> {
                Toast.makeText(this, R.string.no_url_in_shared_text, Toast.LENGTH_SHORT).show()
                finish()
            }
            urls.size == 1 -> handleUri(urls.first().toUri())
            else -> showUrlPickerDialog(urls)
        }
    }

    private fun showUrlPickerDialog(urls: List<String>) {
        var handedOff = false
        AlertDialog.Builder(this)
            .setTitle(R.string.select_url)
            .setItems(urls.toTypedArray()) { _, which ->
                handedOff = true
                handleUri(urls[which].toUri())
            }
            .setOnDismissListener {
                if (!handedOff && !isFinishing) finish()
            }
            .show()
    }

    private fun handleDirectLaunch() {
        val list = Browsers.installed(packageManager, packageName)
        if (list.isEmpty()) {
            Toast.makeText(this, R.string.no_browsers, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val mode = Browsers.openingMode(this)
        if (mode == OpeningMode.ALWAYS || list.size == 1) {
            val target = Browsers.resolve(this)
            if (target != null) {
                openBrowserDirectly(target)
            }
            finish()
            return
        }
        showBrowserChooserDialog(uri = null, host = null, browsers = list)
    }

    private fun handleUri(uri: Uri) {
        val host = UrlExtractor.normalizeHost(uri.toString())
        val (decision, browsers) = Browsers.resolveDecision(this, host)
        when (decision) {
            BrowserResolution.NoBrowsers -> {
                Toast.makeText(this, R.string.no_browsers, Toast.LENGTH_SHORT).show()
                finish()
            }
            is BrowserResolution.OpenDirectly -> {
                openUriInBrowser(uri, decision.packageName)
                finish()
            }
            is BrowserResolution.ShowChooser -> {
                showBrowserChooserDialog(uri = uri, host = host, browsers = browsers)
            }
        }
    }

    private fun showBrowserChooserDialog(
        uri: Uri?,
        host: String?,
        browsers: List<ResolveInfo>,
    ) {
        val dialogBinding = DialogBrowserChooserBinding.inflate(layoutInflater)
        if (uri != null) {
            dialogBinding.chooserUrl.visibility = View.VISIBLE
            dialogBinding.chooserUrl.text = uri.toString()
        } else {
            dialogBinding.chooserUrl.visibility = View.GONE
        }

        if (uri != null && !host.isNullOrBlank()) {
            dialogBinding.rememberDomainCheckbox.visibility = View.VISIBLE
            dialogBinding.rememberDomainCheckbox.text = getString(R.string.remember_domain_choice, host)
        } else {
            dialogBinding.rememberDomainCheckbox.visibility = View.GONE
        }

        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()

        dialogBinding.chooserList.adapter = object : BaseAdapter() {
            override fun getCount(): Int = browsers.size
            override fun getItem(position: Int): Any = browsers[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = convertView?.tag as? RowBrowserChoiceBinding
                    ?: RowBrowserChoiceBinding.inflate(layoutInflater, parent, false)
                        .also { it.root.tag = it }
                val info = browsers[position]
                row.icon.setImageDrawable(info.loadIcon(packageManager))
                row.label.text = info.loadLabel(packageManager)
                return row.root
            }
        }

        dialogBinding.chooserList.setOnItemClickListener { _, _, position, _ ->
            val target = browsers[position].activityInfo.packageName
            if (uri != null && !host.isNullOrBlank() && dialogBinding.rememberDomainCheckbox.isChecked) {
                Browsers.saveRule(this, host, target)
            }
            if (uri != null) {
                openUriInBrowser(uri, target)
            } else {
                openBrowserDirectly(target)
            }
            dialog.dismiss()
            finish()
        }

        dialog.setOnCancelListener { finish() }
        dialog.setOnDismissListener {
            if (!isFinishing) finish()
        }
        dialog.show()
    }

    private fun openUriInBrowser(uri: Uri, target: String) {
        // A fresh intent built from the URI alone. This is the whole point of
        // the app: the session token, toolbar colours and every other extra the
        // caller attached are dropped rather than passed on.
        val clean = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            setPackage(target)
        }

        try {
            startActivity(clean)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_browsers, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openBrowserDirectly(target: String) {
        val launch = packageManager.getLaunchIntentForPackage(target) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(launch)
        } catch (_: ActivityNotFoundException) {
            // Nothing useful to do here.
        }
    }
}
