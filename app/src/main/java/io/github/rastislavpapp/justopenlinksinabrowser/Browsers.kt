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

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import androidx.core.content.edit
import androidx.core.net.toUri

private const val PREFS = "browser_prefs"
private const val RULE_PREFS = "domain_rules"
private const val KEY_TARGET = "target_package"
private const val KEY_MODE = "opening_mode"

/**
 * Finds the browsers installed on the device and remembers the user's
 * opening mode, fixed target browser, and per-domain browser rules.
 */
object Browsers {

    /**
     * A web intent with a scheme but deliberately no host. A concrete URL would
     * be claimed by any app holding a verified app link for that domain, which
     * hides the real browsers from the results.
     */
    private fun webIntent() = Intent(Intent.ACTION_VIEW, "http://".toUri())

    /**
     * Every browser on the device except us, sorted by the name the user sees.
     *
     * MATCH_ALL turns off the resolver's own filtering. Without it the query
     * collapses to the preferred activity for web links, which is this app
     * once it holds the browser role - so the list would come back containing
     * nothing but us.
     */
    fun installed(pm: PackageManager, self: String): List<ResolveInfo> =
        pm.queryIntentActivities(webIntent(), PackageManager.MATCH_ALL)
            .filter { it.activityInfo.packageName != self }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }

    fun openingMode(ctx: Context): OpeningMode =
        OpeningMode.fromPrefValue(prefs(ctx).getString(KEY_MODE, null))

    fun setOpeningMode(ctx: Context, mode: OpeningMode) {
        prefs(ctx).edit { putString(KEY_MODE, mode.prefValue) }
    }

    fun selected(ctx: Context): String? = prefs(ctx).getString(KEY_TARGET, null)

    fun select(ctx: Context, pkg: String) {
        prefs(ctx).edit { putString(KEY_TARGET, pkg) }
    }

    fun ruleForHost(ctx: Context, host: String?): String? {
        val normalized = host?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return rulePrefs(ctx).getString(normalized, null)
    }

    fun saveRule(ctx: Context, host: String, pkg: String) {
        val normalized = host.trim().lowercase()
        if (normalized.isEmpty()) return
        rulePrefs(ctx).edit { putString(normalized, pkg) }
    }

    fun removeRule(ctx: Context, host: String) {
        rulePrefs(ctx).edit { remove(host.trim().lowercase()) }
    }

    fun allRules(ctx: Context): Map<String, String> =
        rulePrefs(ctx).all
            .mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
            .toMap()
            .toSortedMap()

    /**
     * Ensures a valid fallback fixed browser is saved when needed (for ALWAYS mode
     * or direct browser launch).
     */
    fun resolve(ctx: Context): String? {
        val available = installed(ctx.packageManager, ctx.packageName)
            .map { it.activityInfo.packageName }
        if (available.isEmpty()) return null

        val saved = selected(ctx)
        if (saved != null && available.contains(saved)) return saved

        val fallback = available.first()
        select(ctx, fallback)
        return fallback
    }

    fun resolveDecision(ctx: Context, host: String?): Pair<BrowserResolution, List<ResolveInfo>> {
        val list = installed(ctx.packageManager, ctx.packageName)
        val available = list.map { it.activityInfo.packageName }
        val mode = openingMode(ctx)
        val fixed = selected(ctx)
        val hostRule = ruleForHost(ctx, host)
        val decision = BrowserChoicePolicy.decide(available, mode, fixed, hostRule)
        if (decision is BrowserResolution.OpenDirectly && mode == OpeningMode.ALWAYS && fixed != decision.packageName) {
            select(ctx, decision.packageName)
        }
        return decision to list
    }

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun rulePrefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(RULE_PREFS, Context.MODE_PRIVATE)
}
