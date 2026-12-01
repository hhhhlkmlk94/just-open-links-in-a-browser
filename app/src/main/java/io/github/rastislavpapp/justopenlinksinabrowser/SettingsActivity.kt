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

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import io.github.rastislavpapp.justopenlinksinabrowser.databinding.ActivitySettingsBinding
import io.github.rastislavpapp.justopenlinksinabrowser.databinding.RowBrowserBinding
import io.github.rastislavpapp.justopenlinksinabrowser.databinding.RowDomainRuleBinding

/**
 * Configures default browser role status, whether links prompt for any browser
 * or always open in a fixed browser, and manages remembered per-domain rules.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private var browsers: List<ResolveInfo> = emptyList()
    private var updatingModeUi = false

    /** The system role picker reports back here; the role may or may not have changed. */
    private val roleRequest =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Night mode is set in App.onCreate, before any window is themed.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.roleButton.setOnClickListener { requestDefaultBrowser() }
        binding.modeGroup.setOnCheckedChangeListener { _, checkedId ->
            if (updatingModeUi) return@setOnCheckedChangeListener
            val mode = if (checkedId == R.id.modeAlways) OpeningMode.ALWAYS else OpeningMode.ASK
            Browsers.setOpeningMode(this, mode)
            if (mode == OpeningMode.ALWAYS && browsers.isNotEmpty()) {
                Browsers.resolve(this)
            }
            renderModeAndBrowsers()
        }

        keepContentClearOfSystemBars(binding.root)
    }

    /**
     * Pads the content clear of the status and navigation bars.
     */
    private fun keepContentClearOfSystemBars(root: View) {
        val margin = resources.getDimensionPixelSize(R.dimen.screen_margin)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(
                left = bars.left + margin,
                top = bars.top + margin,
                right = bars.right + margin,
                bottom = bars.bottom + margin
            )
            insets
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    /**
     * Re-reads device state. Browsers can be installed or removed, and the
     * browser role or domain rules can change, while this screen sits in the background.
     */
    private fun refresh() {
        browsers = Browsers.installed(packageManager, packageName)

        updatingModeUi = true
        when (Browsers.openingMode(this)) {
            OpeningMode.ASK -> binding.modeAsk.isChecked = true
            OpeningMode.ALWAYS -> binding.modeAlways.isChecked = true
        }
        updatingModeUi = false

        renderModeAndBrowsers()
        renderDomainRules()

        val isDefault = isDefaultBrowser()
        binding.roleStatus.setText(if (isDefault) R.string.is_default else R.string.not_default)
        binding.roleButton.visibility = if (isDefault) View.GONE else View.VISIBLE
    }

    private fun renderModeAndBrowsers() {
        val mode = Browsers.openingMode(this)
        val hasBrowsers = browsers.isNotEmpty()

        binding.empty.visibility = if (hasBrowsers) View.GONE else View.VISIBLE
        binding.browserListContainer.visibility = if (hasBrowsers) View.VISIBLE else View.GONE

        if (mode == OpeningMode.ALWAYS) {
            binding.pickHeading.setText(R.string.pick_heading)
            binding.pickSubtitle.setText(R.string.pick_subtitle_always)
            if (hasBrowsers) Browsers.resolve(this)
        } else {
            binding.pickHeading.setText(R.string.installed_browsers_heading)
            binding.pickSubtitle.setText(R.string.pick_subtitle_ask)
        }

        val selectedPkg = Browsers.selected(this)
        binding.browserListContainer.removeAllViews()
        for (info in browsers) {
            val row = RowBrowserBinding.inflate(layoutInflater, binding.browserListContainer, false)
            val pkg = info.activityInfo.packageName
            row.icon.setImageDrawable(info.loadIcon(packageManager))
            row.label.text = info.loadLabel(packageManager)
            if (mode == OpeningMode.ALWAYS) {
                row.radio.visibility = View.VISIBLE
                row.radio.isChecked = pkg == selectedPkg
                row.root.setOnClickListener {
                    Browsers.select(this, pkg)
                    renderModeAndBrowsers()
                }
            } else {
                row.radio.visibility = View.GONE
                row.root.setOnClickListener(null)
                row.root.isClickable = false
            }
            binding.browserListContainer.addView(row.root)
        }
    }

    private fun renderDomainRules() {
        val rules = Browsers.allRules(this)
        binding.rulesEmpty.visibility = if (rules.isEmpty()) View.VISIBLE else View.GONE
        binding.rulesContainer.visibility = if (rules.isEmpty()) View.GONE else View.VISIBLE
        binding.rulesContainer.removeAllViews()

        val installedLabels = browsers.associate {
            it.activityInfo.packageName to it.loadLabel(packageManager).toString()
        }

        for ((domain, targetPkg) in rules) {
            val row = RowDomainRuleBinding.inflate(layoutInflater, binding.rulesContainer, false)
            row.domainText.text = domain
            row.browserText.text = installedLabels[targetPkg] ?: resolveAppLabel(targetPkg)
            row.deleteRuleButton.setOnClickListener {
                Browsers.removeRule(this, domain)
                renderDomainRules()
            }
            binding.rulesContainer.addView(row.root)
        }
    }

    private fun resolveAppLabel(pkg: String): String = try {
        val appInfo = packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(appInfo).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        getString(R.string.uninstalled_browser, pkg)
    }

    private fun isDefaultBrowser(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                return rm.isRoleHeld(RoleManager.ROLE_BROWSER)
            }
        }
        @Suppress("DEPRECATION")
        val info = packageManager.resolveActivity(
            Intent(Intent.ACTION_VIEW, "http://".toUri()), 0
        )
        return info?.activityInfo?.packageName == packageName
    }

    private fun requestDefaultBrowser() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                roleRequest.launch(rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                return
            }
        }

        // Android 7.0 added the default apps screen. On Android 6 the only way
        // to become the default browser is the Open with dialog and its Always
        // button, so all we can do is point the user at Settings.
        val fallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        } else {
            Toast.makeText(this, R.string.set_default_legacy, Toast.LENGTH_LONG).show()
            Intent(Settings.ACTION_SETTINGS)
        }

        try {
            startActivity(fallback)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.set_default_legacy, Toast.LENGTH_LONG).show()
        }
    }
}
