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

import java.net.URI
import java.util.Locale

/**
 * Pure Kotlin helpers for extracting web URLs from shared text and normalizing
 * domain hosts for per-site browser rules.
 */
object UrlExtractor {

    private val URL_REGEX = Regex(
        """(?<![A-Za-z0-9+.\-])https?://[A-Za-z0-9\-._~:/?#\[\]@!$&'()*+,;=%]+""",
        RegexOption.IGNORE_CASE,
    )

    private const val TRAILING_PUNCTUATION = ".,;:!?\"'()[]{}<>。，、；：！？（）【】《》「」『』"

    fun extractHttpUrls(text: CharSequence?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        return URL_REGEX.findAll(text)
            .map { trimTrailingPunctuation(it.value) }
            .filter { it.length > "https://".length && normalizeHost(it) != null }
            .distinct()
            .toList()
    }

    fun normalizeHost(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return try {
            val host = URI(url.trim()).host ?: return null
            host.trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun trimTrailingPunctuation(raw: String): String {
        var end = raw.length
        while (end > 0 && raw[end - 1] in TRAILING_PUNCTUATION) {
            // Keep balanced closing ')' when an opening '(' exists in the URL (e.g. Wikipedia links).
            if (raw[end - 1] == ')' && raw.substring(0, end).count { it == '(' } >= raw.substring(0, end).count { it == ')' }) {
                break
            }
            end--
        }
        return raw.substring(0, end)
    }
}
