package com.example.odysseyglyph

object LrcUtils {

    private data class PhrasePage(
        val text: String,
        val isMarquee: Boolean,
        val widthPx: Float,
        val weight: Float
    )

    @Volatile
    private var cachedPhrasePages: Triple<String, GlyphFontEngine.FontStyle, List<PhrasePage>>? = null

    fun effectiveFontStyle(
        fontStyle: GlyphFontEngine.FontStyle,
        animationStyle: Int
    ): GlyphFontEngine.FontStyle {
        return if (animationStyle == 3 && fontStyle == GlyphFontEngine.FontStyle.PIXEL_TINY) {
            GlyphFontEngine.FontStyle.MICRO_3X5
        } else {
            fontStyle
        }
    }

    fun parseLrc(lrcContent: String): List<Pair<Long, String>> {
        val parsedLines = mutableListOf<Pair<Long, String>>()
        val lines = lrcContent.split("\n")
        val regex = Regex("\\[(\\d+):(\\d+)\\.(\\d+)\\](.*)")
        
        // Use ICU Transliterator to convert Hindi (Devanagari) and other scripts to Latin-ASCII.
        // Falls back safely if transliteration fails.
        val transliterator = try {
            android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII")
        } catch (e: Exception) {
            null
        }
        
        for (line in lines) {
            val match = regex.find(line.trim())
            if (match != null) {
                val min = match.groupValues[1].toLong()
                val sec = match.groupValues[2].toLong()
                val msStr = match.groupValues[3]
                val ms = if (msStr.length == 2) msStr.toLong() * 10 else msStr.toLong()
                
                val totalMs = min * 60 * 1000 + sec * 1000 + ms
                var text = match.groupValues[4].trim()
                
                if (transliterator != null && text.isNotEmpty()) {
                    text = transliterator.transliterate(text)
                }
                
                if (text.isNotEmpty()) {
                    parsedLines.add(Pair(totalMs, text))
                }
            }
        }
        return parsedLines
    }

    /**
     * Finds the lyric line and computes the formatted frame text (with offset) for a given time.
     * Uses character-length proportional weighting to distribute word timing within a line.
     */
    fun getFrameTextAtTime(
        parsedLines: List<Pair<Long, String>>,
        currentMs: Long,
        fontStyle: GlyphFontEngine.FontStyle,
        animationStyle: Int
    ): Pair<String, Float>? {
        if (parsedLines.isEmpty()) return null

        var lyricIndex = 0
        while (lyricIndex < parsedLines.size - 1 && currentMs >= parsedLines[lyricIndex + 1].first) {
            lyricIndex++
        }
        
        val currentLyric = parsedLines[lyricIndex]
        val nextTimeMs = if (lyricIndex < parsedLines.size - 1) {
            parsedLines[lyricIndex + 1].first
        } else {
            currentLyric.first + 4000L
        }

        val text = currentLyric.second
        val timeSinceStart = currentMs - currentLyric.first
        
        // Trust the LRC timestamps directly
        val lineDuration = (nextTimeMs - currentLyric.first).coerceAtLeast(1L).toFloat()
        
        // Blank during long instrumental gaps (>10s) or if we've passed the line
        if (timeSinceStart < 0 || timeSinceStart > lineDuration || lineDuration > 10000f) {
            return null
        }

        var frameText = ""
        var offsetX = 0f

        if (animationStyle == 3) {
            return getPhraseFrameAtTime(text, timeSinceStart.toFloat(), lineDuration, effectiveFontStyle(fontStyle, animationStyle))
        } else if (animationStyle == 1) {
            // Scroll Left
            frameText = text
            val textWidth = GlyphFontEngine.measureTextWidth(text, fontStyle, autoScale = false)
            val progress = timeSinceStart.toFloat() / lineDuration
            offsetX = 25f - (progress * (textWidth + 25f))
        } else {
            // Flash Word-by-Word with character-length proportional timing
            val words = text.split("\\s+".toRegex()).filter { it.isNotEmpty() }
            if (words.isNotEmpty()) {
                val wordWeights = words.map { word ->
                    var weight = Math.max(3f, word.length.toFloat())
                    if (word.endsWith(",") || word.endsWith(".") || word.endsWith("?") || word.endsWith("!")) {
                        weight += 2f
                    }
                    weight
                }
                val totalWeight = wordWeights.sum()
                
                var accumulatedWeight = 0f
                
                for ((wIdx, word) in words.withIndex()) {
                    val wordWeight = wordWeights[wIdx]
                    val wordStartWeight = accumulatedWeight
                    val wordEndWeight = accumulatedWeight + wordWeight
                    
                    val wordStartTime = (wordStartWeight / totalWeight) * lineDuration
                    val wordEndTime = (wordEndWeight / totalWeight) * lineDuration
                    
                    if (timeSinceStart >= wordStartTime && timeSinceStart < wordEndTime) {
                        val wordDuration = wordEndTime - wordStartTime
                        val timeInWord = timeSinceStart - wordStartTime
                        val chunkProgress = timeInWord / wordDuration
                        
                        // Create a dynamic blank gap at the end of every word to create a discrete strobe effect.
                        // 50ms is too fast for the eye. We use 25% of the word duration, capped at 200ms.
                        val gapDuration = Math.min(200f, wordDuration * 0.25f)
                        if (wordDuration > 100f && timeInWord > wordDuration - gapDuration) {
                            frameText = ""
                            break
                        }
                        
                        // Strip trailing punctuation so it doesn't artificially widen the word and ruin centering
                        val cleanWord = word.trimEnd { it == ',' || it == '.' || it == '?' || it == '!' || it == ';' || it == ':' || it == ')' || it == '"' || it == '\'' }
                        if (cleanWord.isEmpty()) {
                            frameText = ""
                            break
                        }
                        
                        if (animationStyle == 2) {
                            // HYBRID: Flash words, but if a word is too long, scroll it leftwards during its time slice.
                            frameText = cleanWord
                            val textWidth = GlyphFontEngine.measureTextWidth(cleanWord, fontStyle, autoScale = false)
                            if (textWidth > 25f) {
                                offsetX = 25f - (chunkProgress * (textWidth + 25f))
                            } else {
                                offsetX = (25f - textWidth) / 2f
                            }
                        } else {
                            // FLASH: Multi-line or strobe chunks for long words
                            frameText = GlyphFontEngine.formatWordForDisplay(cleanWord, fontStyle, chunkProgress)
                            val textWidth = GlyphFontEngine.measureTextWidth(frameText, fontStyle, autoScale = false)
                            offsetX = (25f - textWidth) / 2f
                        }
                        break
                    }
                    accumulatedWeight += wordWeight
                }
            }
        }
        
        return Pair(frameText, offsetX)
    }

    private fun getPhraseFrameAtTime(
        text: String,
        timeSinceStart: Float,
        lineDuration: Float,
        renderStyle: GlyphFontEngine.FontStyle
    ): Pair<String, Float> {
        val pages = getOrBuildPhrasePages(text, renderStyle)
        if (pages.isEmpty()) return Pair("", 0f)

        val totalWeight = pages.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
        var accWeight = 0f

        for (pIdx in pages.indices) {
            val page = pages[pIdx]
            val pageStart = (accWeight / totalWeight) * lineDuration
            val pageEnd = ((accWeight + page.weight) / totalWeight) * lineDuration
            val isLast = (pIdx == pages.lastIndex)

            if ((timeSinceStart >= pageStart && timeSinceStart < pageEnd) || (isLast && timeSinceStart >= pageStart)) {
                val pageDuration = (pageEnd - pageStart).coerceAtLeast(1f)
                val timeInPage = (timeSinceStart - pageStart).coerceAtLeast(0f)

                // Only insert a brief blink when an identical phrase repeats consecutively.
                if (pIdx > 0 && page.text == pages[pIdx - 1].text) {
                    val repeatBlinkMs = kotlin.math.min(75f, pageDuration * 0.2f)
                    if (pageDuration > 140f && timeInPage < repeatBlinkMs) {
                        return Pair("", 0f)
                    }
                }

                if (page.isMarquee) {
                    val progress = (timeInPage / pageDuration).coerceIn(0f, 1f)
                    val endX = 24f - page.widthPx
                    val offsetX = when {
                        progress <= 0.20f -> 1f
                        progress >= 0.85f -> endX
                        else -> {
                            val t = (progress - 0.20f) / 0.65f
                            1f + t * (endX - 1f)
                        }
                    }
                    return Pair(page.text, offsetX)
                }

                val offsetX = if (page.text.contains('\n')) {
                    0f
                } else {
                    (25f - page.widthPx) / 2f
                }
                return Pair(page.text, offsetX)
            }
            accWeight += page.weight
        }

        return Pair("", 0f)
    }

    private fun getOrBuildPhrasePages(
        text: String,
        renderStyle: GlyphFontEngine.FontStyle
    ): List<PhrasePage> {
        val cached = cachedPhrasePages
        if (cached != null && cached.first == text && cached.second == renderStyle) {
            return cached.third
        }
        val built = buildPhrasePages(text, renderStyle)
        cachedPhrasePages = Triple(text, renderStyle, built)
        return built
    }

    private fun buildPhrasePages(
        text: String,
        renderStyle: GlyphFontEngine.FontStyle
    ): List<PhrasePage> {
        val rawTokens = text.split("\\s+".toRegex()).filter { it.isNotEmpty() }
        if (rawTokens.isEmpty()) return emptyList()

        val words = mutableListOf<String>()
        val clauseEnds = mutableListOf<Boolean>()
        for (raw in rawTokens) {
            val cleaned = raw.trim { it == ',' || it == '.' || it == ';' || it == ':' || it == '(' || it == ')' || it == '"' }
            if (cleaned.isEmpty()) continue
            val hasPause = raw.endsWith(",") || raw.endsWith(".") || raw.endsWith("?") || raw.endsWith("!") || raw.endsWith(";")
            words.add(cleaned)
            clauseEnds.add(hasPause)
        }
        if (words.isEmpty()) return emptyList()

        val pages = mutableListOf<PhrasePage>()
        val singleLineMax = 23f
        val canStack = (renderStyle == GlyphFontEngine.FontStyle.MICRO_3X5)
        val twoLineMax = 21f
        val threeLineEdgeMax = 17f
        val threeLineMidMax = 23f

        var idx = 0
        while (idx < words.size) {
            var bestEnd = -1
            var bestText = ""
            var bestWidth = 0f

            val maxEnd = kotlin.math.min(words.lastIndex, idx + 8)
            for (end in idx..maxEnd) {
                val slice = words.subList(idx, end + 1)
                val oneLine = slice.joinToString(" ")
                val oneW = GlyphFontEngine.measureTextWidth(oneLine, renderStyle, autoScale = false)
                if (oneW <= singleLineMax) {
                    bestEnd = end
                    bestText = oneLine
                    bestWidth = oneW
                    continue
                }

                if (canStack && slice.size >= 2) {
                    var bestSplitDiff = Float.MAX_VALUE
                    var splitCandidate: String? = null
                    var splitMaxW = 0f

                    for (split in idx until end) {
                        val r1 = words.subList(idx, split + 1).joinToString(" ")
                        val r2 = words.subList(split + 1, end + 1).joinToString(" ")
                        val w1 = GlyphFontEngine.measureTextWidth(r1, renderStyle, autoScale = false)
                        val w2 = GlyphFontEngine.measureTextWidth(r2, renderStyle, autoScale = false)
                        if (w1 <= twoLineMax && w2 <= twoLineMax) {
                            val diff = kotlin.math.abs(w1 - w2)
                            if (diff < bestSplitDiff) {
                                bestSplitDiff = diff
                                splitCandidate = "$r1\n$r2"
                                splitMaxW = kotlin.math.max(w1, w2)
                            }
                        }
                    }

                    if (splitCandidate != null) {
                        bestEnd = end
                        bestText = splitCandidate
                        bestWidth = splitMaxW
                        continue
                    }

                    if (slice.size >= 3) {
                        var bestTriDiff = Float.MAX_VALUE
                        var triCandidate: String? = null
                        var triMaxW = 0f

                        for (s1 in idx until end - 1) {
                            val r1 = words.subList(idx, s1 + 1).joinToString(" ")
                            val w1 = GlyphFontEngine.measureTextWidth(r1, renderStyle, autoScale = false)
                            if (w1 > threeLineEdgeMax) break

                            for (s2 in s1 + 1 until end) {
                                val r2 = words.subList(s1 + 1, s2 + 1).joinToString(" ")
                                val w2 = GlyphFontEngine.measureTextWidth(r2, renderStyle, autoScale = false)
                                if (w2 > threeLineMidMax) break

                                val r3 = words.subList(s2 + 1, end + 1).joinToString(" ")
                                val w3 = GlyphFontEngine.measureTextWidth(r3, renderStyle, autoScale = false)
                                if (w3 <= threeLineEdgeMax) {
                                    // Prefer even top/bottom symmetry and well-filled middle row
                                    val edgeDiff = kotlin.math.abs(w1 - w3)
                                    val midBalance = kotlin.math.abs(w2 - (w1 + w3) / 2f) * 0.5f
                                    val score = edgeDiff + midBalance
                                    if (score < bestTriDiff) {
                                        bestTriDiff = score
                                        triCandidate = "$r1\n$r2\n$r3"
                                        triMaxW = kotlin.math.max(w2, kotlin.math.max(w1, w3))
                                    }
                                }
                            }
                        }

                        if (triCandidate != null) {
                            bestEnd = end
                            bestText = triCandidate
                            bestWidth = triMaxW
                            continue
                        }
                    }
                }

                // Stop scanning further once combined single-line width exceeds total 3-row capacity
                if (!canStack || oneW > 61f) {
                    break
                }
            }

            if (bestEnd >= idx) {
                val charCount = bestText.count { !it.isWhitespace() }
                val pauseBonus = if (clauseEnds[bestEnd]) 1.5f else 0f
                val weight = kotlin.math.max(4f, charCount.toFloat()) + pauseBonus
                pages.add(PhrasePage(bestText, isMarquee = false, widthPx = bestWidth, weight = weight))
                idx = bestEnd + 1
            } else {
                // Single word wider than 23px: try 2-line hyphenation on MICRO_3X5, else marquee scroll
                val word = words[idx]
                val pauseBonus = if (clauseEnds[idx]) 1.5f else 0f
                var hyphenText: String? = null
                var hyphenMaxW = 0f

                if (canStack && word.length >= 2) {
                    var bestDiff = Float.MAX_VALUE
                    for (cut in 1 until word.length) {
                        val p1 = word.substring(0, cut) + "-"
                        val p2 = word.substring(cut)
                        val w1 = GlyphFontEngine.measureTextWidth(p1, renderStyle, autoScale = false)
                        val w2 = GlyphFontEngine.measureTextWidth(p2, renderStyle, autoScale = false)
                        if (w1 <= twoLineMax && w2 <= twoLineMax) {
                            val diff = kotlin.math.abs(w1 - w2)
                            if (diff < bestDiff) {
                                bestDiff = diff
                                hyphenText = "$p1\n$p2"
                                hyphenMaxW = kotlin.math.max(w1, w2)
                            }
                        }
                    }
                }

                if (hyphenText != null) {
                    val charCount = hyphenText.count { !it.isWhitespace() }
                    pages.add(
                        PhrasePage(
                            text = hyphenText,
                            isMarquee = false,
                            widthPx = hyphenMaxW,
                            weight = kotlin.math.max(4f, charCount.toFloat()) + pauseBonus
                        )
                    )
                } else {
                    val w = GlyphFontEngine.measureTextWidth(word, renderStyle, autoScale = false)
                    pages.add(
                        PhrasePage(
                            text = word,
                            isMarquee = true,
                            widthPx = w,
                            weight = kotlin.math.max(5f, word.length.toFloat()) + pauseBonus
                        )
                    )
                }
                idx++
            }
        }

        return pages
    }
}
