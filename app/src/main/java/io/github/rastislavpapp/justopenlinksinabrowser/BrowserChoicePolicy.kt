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

enum class OpeningMode(val prefValue: String) {
    ASK("ask"),
    ALWAYS("always");

    companion object {
        val DEFAULT: OpeningMode = ASK

        fun fromPrefValue(value: String?): OpeningMode =
            entries.firstOrNull { it.prefValue == value } ?: DEFAULT
    }
}

sealed interface BrowserResolution {
    data object NoBrowsers : BrowserResolution
    data class OpenDirectly(val packageName: String) : BrowserResolution
    data class ShowChooser(val availablePackages: List<String>) : BrowserResolution
}

/**
 * Decides whether a link should open immediately in a specific browser or
 * present the browser chooser dialog.
 */
object BrowserChoicePolicy {

    fun decide(
        availablePackages: List<String>,
        mode: OpeningMode,
        fixedPackage: String?,
        hostRulePackage: String?,
    ): BrowserResolution {
        if (availablePackages.isEmpty()) return BrowserResolution.NoBrowsers

        if (hostRulePackage != null && hostRulePackage in availablePackages) {
            return BrowserResolution.OpenDirectly(hostRulePackage)
        }

        if (availablePackages.size == 1) {
            return BrowserResolution.OpenDirectly(availablePackages.first())
        }

        return when (mode) {
            OpeningMode.ASK -> BrowserResolution.ShowChooser(availablePackages)
            OpeningMode.ALWAYS -> {
                val target = if (fixedPackage != null && fixedPackage in availablePackages) {
                    fixedPackage
                } else {
                    availablePackages.first()
                }
                BrowserResolution.OpenDirectly(target)
            }
        }
    }
}
