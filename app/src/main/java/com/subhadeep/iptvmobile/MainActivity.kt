package com.subhadeep.iptvmobile

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.ProgressBar
import android.widget.HorizontalScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

private const val DEFAULT_PLAYLIST_URL = "https://raw.githubusercontent.com/subhadeephazra/India-Global-IPTV/main/master.m3u"
private const val LATEST_RELEASE_API = "https://api.github.com/repos/subhadeephazra/IPTV-Mobile/releases/latest"

data class Channel(
    val name: String,
    val url: String,
    val group: String,
    val language: String,
    val category: String
)

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val channels = mutableListOf<Channel>()
    private var selectedLanguage = "Odia"
    private var selectedCategory = "All"
    private val selectedLanguages = linkedSetOf<String>()
    private val selectedCategories = linkedSetOf<String>()
    private val availableLanguages = mutableListOf<String>()
    private val availableCategories = mutableListOf<String>()
    private var hasSavedLanguageSelection = false
    private var hasSavedCategorySelection = false
    private var playlistUrl = DEFAULT_PLAYLIST_URL
    private var player: ExoPlayer? = null
    private lateinit var root: LinearLayout
    private lateinit var channelList: LinearLayout
    private lateinit var playerView: PlayerView
    private lateinit var playerContainer: FrameLayout
    private lateinit var fullscreenButton: Button
    private var isFullscreen = false
    private var pendingUpdateUrl: String? = null
    private var pendingUpdateVersion: String? = null
    private var pendingUpdateNotes: String? = null
    private var updateDownloadRunning = false
    private lateinit var search: EditText
    private lateinit var status: TextView
    private lateinit var loadingSpinner: ProgressBar
    private lateinit var loadingProgress: ProgressBar
    private lateinit var loadingLabel: TextView
    private lateinit var languageBar: LinearLayout
    private lateinit var categoryBar: LinearLayout


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(12, 15, 24)
        window.navigationBarColor = Color.rgb(12, 15, 24)
        loadPreferences()
        buildScreen()
        loadPlaylist()
        checkForUpdates(showUpToDate = false)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildScreen() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(12, 15, 24))
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "IPTV  •  MOBILE"
            textSize = 22f
            setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        header.addView(title, LinearLayout.LayoutParams(0, dp(48), 1f))
        val refresh = Button(this).apply {
            text = "Refresh"
            setOnClickListener { loadPlaylist() }
        }
        header.addView(refresh)
        val settings = Button(this).apply {
            text = "Settings"
            isAllCaps = false
            setOnClickListener { showSettings() }
        }
        header.addView(settings)
        root.addView(header)

        val subtitle = TextView(this).apply {
            text = "Your channels, your preferences"
            textSize = 13f
            setTextColor(Color.LTGRAY)
        }
        root.addView(subtitle)

        languageBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(2))
        }
        val languageScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(languageBar, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        root.addView(languageScroll, LinearLayout.LayoutParams(-1, dp(58)))

        categoryBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(2))
        }
        val categoryScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(categoryBar, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        root.addView(categoryScroll, LinearLayout.LayoutParams(-1, dp(52)))

        search = EditText(this).apply {
            hint = "Search channels"
            setSingleLine(true)
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setPadding(dp(12), 0, dp(12), 0)
            setBackgroundColor(Color.rgb(30, 35, 48))
            addTextChangedListener(SimpleTextWatcher { renderChannels() })
        }
        root.addView(search, LinearLayout.LayoutParams(-1, dp(46)))

        status = TextView(this).apply {
            text = "Ready to load channels"
            textSize = 12f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(8), 0, dp(4))
        }
        root.addView(status)

        val loadingRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(8))
        }
        loadingSpinner = ProgressBar(this).apply {
            isIndeterminate = true
            visibility = View.GONE
        }
        loadingRow.addView(loadingSpinner, LinearLayout.LayoutParams(dp(22), dp(22)).apply {
            marginEnd = dp(10)
        })
        val progressColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        loadingLabel = TextView(this).apply {
            text = "Refreshing playlist…"
            textSize = 11f
            setTextColor(Color.LTGRAY)
        }
        progressColumn.addView(loadingLabel)
        loadingProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(190, 35, 55))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(48, 54, 68))
        }
        progressColumn.addView(loadingProgress, LinearLayout.LayoutParams(-1, dp(6)).apply {
            topMargin = dp(5)
        })
        loadingRow.addView(progressColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(loadingRow, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))

        playerContainer = FrameLayout(this).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(-1, dp(220))
            setBackgroundColor(Color.BLACK)
        }
        playerView = PlayerView(this).apply {
            useController = true
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        }
        playerContainer.addView(playerView)

        fullscreenButton = Button(this).apply {
            text = "⛶"
            textSize = 22f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(170, 20, 24, 34))
            setOnClickListener { toggleFullscreen() }
        }
        val fullscreenParams = FrameLayout.LayoutParams(dp(52), dp(48), Gravity.END or Gravity.TOP).apply {
            topMargin = dp(8)
            marginEnd = dp(8)
        }
        playerContainer.addView(fullscreenButton, fullscreenParams)
        root.addView(playerContainer)

        val scroll = ScrollView(this)
        channelList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(channelList)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val footer = TextView(this).apply {
            text = "Built with ❤️ by Subhadeep Hazra"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(170, 176, 190))
            setPadding(0, dp(10), 0, dp(4))
        }
        root.addView(footer)
        setContentView(root)
        renderFilters()
    }

    private fun renderFilters() {
        languageBar.removeAllViews()
        availableLanguages.filter { selectedLanguages.contains(it) }.forEach { lang ->
            languageBar.addView(filterButton(lang, selectedLanguage == lang) {
                selectedLanguage = lang
                saveCurrentFilters()
                renderFilters()
                renderChannels()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42)).apply {
                marginEnd = dp(8)
            })
        }
        categoryBar.removeAllViews()
        (listOf("All") + availableCategories.filter { selectedCategories.contains(it) }).forEach { category ->
            categoryBar.addView(filterButton(category, selectedCategory == category) {
                selectedCategory = category
                saveCurrentFilters()
                renderFilters()
                renderChannels()
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38)).apply {
                marginEnd = dp(6)
            })
        }
    }

    private fun filterButton(label: String, active: Boolean, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = if (label.length > 11) 10f else 11f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(if (active) Color.rgb(190, 35, 55) else Color.rgb(39, 45, 60))
            setOnClickListener { action() }
            minHeight = 0
            minimumHeight = 0
            stateListAnimator = null
        }



    private fun saveCurrentFilters() {
        getSharedPreferences("iptv_mobile_settings", MODE_PRIVATE).edit()
            .putString("current_language", selectedLanguage)
            .putString("current_category", selectedCategory)
            .apply()
    }

    private fun loadPreferences() {
        val prefs = getSharedPreferences("iptv_mobile_settings", MODE_PRIVATE)
        val savedPlaylistUrl = prefs.getString("playlist_url", DEFAULT_PLAYLIST_URL) ?: DEFAULT_PLAYLIST_URL
        playlistUrl = if (savedPlaylistUrl == "https://iptv-org.github.io/iptv/index.m3u") DEFAULT_PLAYLIST_URL else savedPlaylistUrl
        selectedLanguage = prefs.getString("current_language", "Odia") ?: "Odia"
        selectedCategory = prefs.getString("current_category", "All") ?: "All"
        selectedLanguages.clear()
        hasSavedLanguageSelection = prefs.contains("selected_languages")
        selectedLanguages.addAll(prefs.getStringSet("selected_languages", emptySet()) ?: emptySet())
        selectedCategories.clear()
        hasSavedCategorySelection = prefs.contains("selected_categories")
        selectedCategories.addAll(prefs.getStringSet("selected_categories", emptySet()) ?: emptySet())

    }

    private fun showSettings() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val urlInput = EditText(this).apply {
            setSingleLine(true)
            hint = "Paste M3U playlist URL"
            setText(playlistUrl)
            textSize = 14f
        }
        panel.addView(TextView(this).apply { text = "Playlist URL"; textSize = 14f })
        panel.addView(urlInput)
        panel.addView(TextView(this).apply {
            text = "Languages available in playlist"
            textSize = 14f
            setPadding(0, dp(14), 0, dp(4))
        })
        val languageChecks = availableLanguages.associateWith { lang ->
            CheckBox(this).apply { text = lang; isChecked = selectedLanguages.contains(lang) }
        }
        languageChecks.values.forEach { panel.addView(it) }
        panel.addView(TextView(this).apply {
            text = "Categories / groups available in playlist"
            textSize = 14f
            setPadding(0, dp(12), 0, dp(4))
        })
        val categoryChecks = availableCategories.associateWith { category ->
            CheckBox(this).apply { text = category; isChecked = selectedCategories.contains(category) }
        }
        categoryChecks.values.forEach { panel.addView(it) }
        val scroll = ScrollView(this).apply { addView(panel) }
        AlertDialog.Builder(this)
            .setTitle("Playlist & preferences")
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Check for updates") { _, _ -> checkForUpdates(showUpToDate = true) }
            .setPositiveButton("Save") { _, _ ->
                val newUrl = urlInput.text.toString().trim()
                val newLanguages = languageChecks.filterValues { it.isChecked }.keys
                val newCategories = categoryChecks.filterValues { it.isChecked }.keys
                if (newUrl.isBlank() || !(newUrl.startsWith("http://") || newUrl.startsWith("https://"))) {
                    Toast.makeText(this, "Enter a valid playlist URL.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                if (newLanguages.isEmpty() || newCategories.isEmpty()) {
                    Toast.makeText(this, "Select at least one language and one category.", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                playlistUrl = newUrl
                selectedLanguages.clear()
                selectedLanguages.addAll(newLanguages)
                selectedCategories.clear()
                selectedCategories.addAll(newCategories)
                if (!selectedLanguages.contains(selectedLanguage)) selectedLanguage = selectedLanguages.first()
                selectedCategory = "All"
                hasSavedLanguageSelection = true
                hasSavedCategorySelection = true
                saveCurrentFilters()
                getSharedPreferences("iptv_mobile_settings", MODE_PRIVATE).edit()
                    .putString("playlist_url", playlistUrl)
                    .putStringSet("selected_languages", selectedLanguages.toSet())
                    .putStringSet("selected_categories", selectedCategories.toSet())
                    .apply()
                renderFilters()
                loadPlaylist()
                Toast.makeText(this, "Preferences saved.", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun loadPlaylist() {
        runOnUiThread {
            status.text = "Refreshing playlist…"
            loadingLabel.text = "Connecting to playlist…"
            loadingSpinner.visibility = View.VISIBLE
            loadingProgress.progress = 0
        }
        worker.execute {
            try {
                val connection = (URL(playlistUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 60000
                    setRequestProperty("User-Agent", "IPTV-Mobile/1.0")
                }
                connection.connect()
                val totalBytes = connection.contentLengthLong
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                connection.inputStream.use { input ->
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        if (totalBytes > 0L) {
                            val percent = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                            runOnUiThread {
                                loadingLabel.text = "Downloading playlist… $percent%"
                                loadingProgress.progress = percent
                            }
                        } else {
                            runOnUiThread { loadingLabel.text = "Downloading playlist… " + (downloaded / 1024) + " KB" }
                        }
                    }
                }
                connection.disconnect()
                runOnUiThread { loadingLabel.text = "Processing channels…" }
                val body = output.toString(Charsets.UTF_8.name())
                val parsed = parseM3u(body)
                runOnUiThread {
                    loadingProgress.progress = 100
                    loadingLabel.text = "100% complete"
                    loadingSpinner.visibility = View.GONE
                    channels.clear()
                    channels.addAll(parsed)
                    availableLanguages.clear()
                    availableLanguages.addAll(parsed.map { it.language }.distinct().sortedBy { it.lowercase(Locale.ROOT) })
                    availableCategories.clear()
                    availableCategories.addAll(parsed.map { it.category }.distinct().sortedBy { it.lowercase(Locale.ROOT) })
                    if (!hasSavedLanguageSelection) {
                        val defaultLanguageNames = setOf("Odia", "Bengali", "Hindi")
                        selectedLanguages.clear()
                        selectedLanguages.addAll(availableLanguages.filter { it in defaultLanguageNames })
                    }
                    if (!hasSavedCategorySelection) {
                        val preferredCategories = listOf("News", "Entertainment", "Devotional", "Music")
                        val preferredMatches = preferredCategories.mapNotNull { preferred ->
                            availableCategories.firstOrNull { it.equals(preferred, ignoreCase = true) }
                        }
                        selectedCategories.clear()
                        selectedCategories.addAll(if (preferredMatches.isNotEmpty()) preferredMatches else availableCategories.take(4))
                    }
                    selectedLanguages.retainAll(availableLanguages.toSet())
                    selectedCategories.retainAll(availableCategories.toSet())
                    if (!selectedLanguages.contains(selectedLanguage)) selectedLanguage = selectedLanguages.firstOrNull() ?: ""
                    if (selectedCategory != "All" && !availableCategories.contains(selectedCategory)) selectedCategory = "All"
                    renderFilters()
                    status.text = if (parsed.isEmpty()) "No channels found. Check playlist URL." else "${parsed.size} channels loaded • choose languages/categories in Settings"
                    renderChannels()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    loadingSpinner.visibility = View.GONE
                    loadingLabel.text = "Refresh failed"
                    status.text = "Could not load playlist. Check your internet connection and try Refresh."
                    Toast.makeText(this, error.message ?: "Playlist error", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun parseM3u(text: String): List<Channel> {
        val result = mutableListOf<Channel>()
        var name = ""
        var group = ""
        var tvgLanguage = ""
        var currentTvgId = ""
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("#EXTINF", true)) {
                name = line.substringAfterLast(',', "").trim().ifBlank { "Unknown channel" }
                group = Regex("""group-title=["']([^"']*)["']""", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1).orEmpty()
                tvgLanguage = Regex("""tvg-language=["']([^"']*)["']""", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1).orEmpty()
                val tvgId = Regex("""tvg-id=["']([^"']*)["']""", RegexOption.IGNORE_CASE).find(line)?.groupValues?.get(1).orEmpty()
                currentTvgId = tvgId
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                val streamUrl = line
                val language = detectLanguage(tvgLanguage, "$group $name $currentTvgId")
                val category = group.trim().ifBlank { detectCategory(name) }
                result.add(Channel(name, streamUrl, group, language, category))
            }
        }
        return result.distinctBy { it.url }
    }

    // Built-in channel-specific overrides for channels whose playlist metadata is missing or incorrect.
    // Matching is case-insensitive against the channel/group/tvg-id text.
    private val channelLanguageOverrides = listOf(
        "prameya news7" to "Odia", "prameya news" to "Odia", "kanak news" to "Odia",
        "otv" to "Odia", "argus news" to "Odia", "kalinga tv" to "Odia",
        "nandighosha tv" to "Odia", "news18 odia" to "Odia", "zee odisha" to "Odia",
        "zee bangla" to "Bengali", "abp ananda" to "Bengali", "star jalsha" to "Bengali",
        "colors bangla" to "Bengali", "news18 bangla" to "Bengali", "aakash aath" to "Bengali",
        "aaj tak" to "Hindi", "abp news" to "Hindi", "zee news" to "Hindi",
        "india tv" to "Hindi", "ndtv india" to "Hindi", "news18 india" to "Hindi",
        "sahara samay" to "Hindi", "bharat 24" to "Hindi"
    )

    private fun detectLanguage(metadata: String, fallbackText: String): String {
        val s = fallbackText.lowercase(Locale.ROOT)
        channelLanguageOverrides.firstOrNull { (channelKey, _) -> s.contains(channelKey) }
            ?.let { return it.second }
        val explicit = metadata.trim()
        if (explicit.isNotBlank()) {
            val label = explicit.split(Regex("[,;/|]")).first().trim().lowercase(Locale.ROOT)
            return when (label) {
                "en" -> "English"
                "or", "ori" -> "Odia"
                "bn", "ben" -> "Bengali"
                "hi", "hin" -> "Hindi"
                "ta", "tam" -> "Tamil"
                "te", "tel" -> "Telugu"
                "ml", "mal" -> "Malayalam"
                "kn", "kan" -> "Kannada"
                "mr", "mar" -> "Marathi"
                "pa", "pan" -> "Punjabi"
                "gu", "guj" -> "Gujarati"
                "ur" -> "Urdu"
                "as" -> "Assamese"
                "ne" -> "Nepali"
                "es" -> "Spanish"
                "fr" -> "French"
                "ar" -> "Arabic"
                else -> explicit.split(Regex("[,;/|]")).first().trim()
                    .replace(Regex("\\s+"), " ")
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
            }
        }
        when {
            Regex("""\b(odia|oriya|ori)\b""").containsMatchIn(s) || s.contains("ଓଡ଼ିଆ") -> return "Odia"
            Regex("""\b(bengali|bangla|ben)\b""").containsMatchIn(s) || s.contains("বাংলা") -> return "Bengali"
            Regex("""\b(hindi|hin)\b""").containsMatchIn(s) || s.contains("हिंदी") -> return "Hindi"
            Regex("""\b(english|eng)\b""").containsMatchIn(s) -> return "English"
            Regex("""\b(tamil|tam)\b""").containsMatchIn(s) -> return "Tamil"
            Regex("""\b(telugu|tel)\b""").containsMatchIn(s) -> return "Telugu"
            Regex("""\b(malayalam|mal)\b""").containsMatchIn(s) -> return "Malayalam"
            Regex("""\b(kannada|kan)\b""").containsMatchIn(s) -> return "Kannada"
            Regex("""\b(marathi|mar)\b""").containsMatchIn(s) -> return "Marathi"
            Regex("""\b(punjabi|pan)\b""").containsMatchIn(s) -> return "Punjabi"
            Regex("""\b(gujarati|guj)\b""").containsMatchIn(s) -> return "Gujarati"
        }
        return "Unspecified"
    }

    private fun detectCategory(name: String): String {
        val s = name.lowercase(Locale.ROOT)
        return when {
            listOf("cartoon", "kids", "children", "animation", "animated", "pogo", "nick", "discovery kids").any { s.contains(it) } -> "Cartoons"
            listOf("news", "समाचार", "ସମ୍ବାଦ", "খবর").any { s.contains(it) } -> "News"
            listOf("devotional", "spiritual", "bhakti", "religious", "ଆଧ୍ୟାତ୍ମିକ", "भक्ति").any { s.contains(it) } -> "Devotional"
            listOf("music", "songs", "song", "radio", "ଗୀତ", "সঙ্গীত").any { s.contains(it) } -> "Music"
            listOf("entertainment", "general", "movie", "movies", "serial", "entertain").any { s.contains(it) } -> "Entertainment"
            else -> "Other"
        }
    }

    private fun renderChannels() {
        if (!::channelList.isInitialized) return
        channelList.removeAllViews()
        val query = search.text?.toString()?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val visible = channels.filter {
            selectedLanguages.contains(it.language) && it.language == selectedLanguage &&
                (selectedCategory == "All" || (selectedCategories.contains(it.category) && it.category == selectedCategory)) &&
                (query.isBlank() || it.name.lowercase(Locale.ROOT).contains(query) || it.group.lowercase(Locale.ROOT).contains(query))
        }.sortedBy { it.name.lowercase(Locale.ROOT) }
        status.text = "${visible.size} channels • ${channels.size} fetched" + if (selectedCategory == "All") "" else " • $selectedCategory"
        if (visible.isEmpty()) {
            val empty = TextView(this).apply {
                text = "No channels in this filter. Check your saved language/category settings or playlist."
                setTextColor(Color.LTGRAY)
                textSize = 14f
                setPadding(dp(8), dp(24), dp(8), dp(24))
            }
            channelList.addView(empty)
        }
        visible.forEach { channel ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                setBackgroundColor(Color.rgb(26, 31, 44))
                setOnClickListener { play(channel) }
            }
            val channelName = TextView(this).apply {
                text = channel.name
                textSize = 16f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            }
            val meta = TextView(this).apply {
                text = "${channel.category}  •  ${channel.language}"
                textSize = 12f
                setTextColor(Color.rgb(174, 181, 196))
            }
            item.addView(channelName)
            item.addView(meta)
            val params = LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
            channelList.addView(item, params)
        }
    }

    private fun play(channel: Channel) {
        try {
            if (player == null) {
                player = ExoPlayer.Builder(this).build()
                playerView.player = player
            }
            playerContainer.visibility = View.VISIBLE
            player?.setMediaItem(MediaItem.fromUri(channel.url))
            player?.prepare()
            player?.playWhenReady = true
            status.text = "Now playing: ${channel.name}"
            playerView.requestFocus()
        } catch (error: Exception) {
            Toast.makeText(this, "Unable to play this stream: ${error.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun toggleFullscreen() {
        if (!::playerContainer.isInitialized) return
        isFullscreen = !isFullscreen
        if (isFullscreen) {
            root.childrenVisibilityExcept(playerContainer, View.GONE)
            root.setPadding(0, 0, 0, 0)
            playerContainer.layoutParams = LinearLayout.LayoutParams(-1, -1)
            fullscreenButton.text = "✕"
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                )
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            root.setPadding(dp(16), dp(12), dp(16), dp(8))
            playerContainer.layoutParams = LinearLayout.LayoutParams(-1, dp(220))
            fullscreenButton.text = "⛶"
            root.childrenVisibilityExcept(playerContainer, View.VISIBLE)
            playerContainer.visibility = View.VISIBLE
        }
    }

    private fun LinearLayout.childrenVisibilityExcept(exception: View, visibility: Int) {
        for (index in 0 until childCount) {
            val child = getChildAt(index)
            if (child !== exception) child.visibility = visibility
        }
    }


    private fun versionParts(value: String): List<Int> =
        Regex("""\d+""").findAll(value).mapNotNull { it.value.toIntOrNull() }.toList()

    private fun isNewerVersion(latest: String, current: String): Boolean {
        val a = versionParts(latest)
        val b = versionParts(current)
        if (a.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        return false
    }

    private fun checkForUpdates(showUpToDate: Boolean) {
        worker.execute {
            try {
                val connection = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12000
                    readTimeout = 15000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "IPTV-Mobile-Android")
                }
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val release = JSONObject(response)
                val tag = release.optString("tag_name").removePrefix("v")
                val current = packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.0"
                val assets = release.optJSONArray("assets")
                var apkUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        if (asset.optString("name") == "IPTV-Mobile.apk") {
                            apkUrl = asset.optString("browser_download_url").takeIf { it.startsWith("https://") }
                            break
                        }
                    }
                }
                val notes = release.optString("body").take(700)
                runOnUiThread {
                    if (apkUrl != null && isNewerVersion(tag, current)) {
                        pendingUpdateUrl = apkUrl
                        pendingUpdateVersion = tag
                        pendingUpdateNotes = notes
                        showUpdateAvailable(tag, current, notes)
                    } else if (showUpToDate) {
                        Toast.makeText(this, "You are using the latest version ($current).", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (_: Exception) {
                if (showUpToDate) runOnUiThread {
                    Toast.makeText(this, "Could not check for updates. Please try again.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun showUpdateAvailable(version: String, current: String, notes: String) {
        val details = "Current version: $current\nLatest version: $version\n\n" +
            (notes.ifBlank { "A newer version of IPTV Mobile is available." })
        AlertDialog.Builder(this)
            .setTitle("IPTV Mobile update available")
            .setMessage(details)
            .setPositiveButton("Update Now") { _, _ -> requestUpdateInstallPermissionAndDownload() }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun requestUpdateInstallPermissionAndDownload() {
        val url = pendingUpdateUrl ?: return
        val version = pendingUpdateVersion ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, "Allow IPTV Mobile to install updates, then return to the app.", Toast.LENGTH_LONG).show()
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            startActivity(intent)
            return
        }
        downloadAndInstallUpdate(url, version)
    }

    private fun downloadAndInstallUpdate(url: String, version: String) {
        if (updateDownloadRunning) return
        pendingUpdateUrl = null
        pendingUpdateVersion = null
        updateDownloadRunning = true
        loadingSpinner.visibility = View.VISIBLE
        loadingProgress.progress = 0
        loadingLabel.text = "Downloading IPTV Mobile v$version…"
        worker.execute {
            try {
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 60000
                    setRequestProperty("User-Agent", "IPTV-Mobile-Android")
                }
                val total = connection.contentLengthLong
                val apkFile = File(cacheDir, "IPTV-Mobile-$version.apk")
                var downloaded = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            downloaded += count
                            val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else -1
                            runOnUiThread {
                                loadingLabel.text = if (percent >= 0)
                                    "Downloading IPTV Mobile v$version… $percent%"
                                else
                                    "Downloading IPTV Mobile v$version… ${downloaded / 1024} KB"
                                if (percent >= 0) loadingProgress.progress = percent
                            }
                        }
                    }
                }
                connection.disconnect()
                if (apkFile.length() < 100_000L) throw IllegalStateException("Downloaded APK appears incomplete.")
                runOnUiThread {
                    loadingProgress.progress = 100
                    loadingLabel.text = "IPTV Mobile v$version downloaded — opening installer…"
                    loadingSpinner.visibility = View.GONE
                    updateDownloadRunning = false
                    val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apkFile)
                    val installIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                        data = uri
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        putExtra(Intent.EXTRA_RETURN_RESULT, true)
                    }
                    startActivity(installIntent)
                }
            } catch (error: Exception) {
                runOnUiThread {
                    updateDownloadRunning = false
                    loadingSpinner.visibility = View.GONE
                    loadingLabel.text = "Update download failed"
                    Toast.makeText(this, "Update failed: ${error.message ?: "Please try again."}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (pendingUpdateUrl != null && !updateDownloadRunning &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls())) {
            val url = pendingUpdateUrl
            val version = pendingUpdateVersion
            if (url != null && version != null) downloadAndInstallUpdate(url, version)
        }
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        if (isFullscreen) {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        player?.release()
        player = null
        worker.shutdownNow()
        super.onDestroy()
    }
}

private class SimpleTextWatcher(private val onChanged: () -> Unit) : android.text.TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = onChanged()
    override fun afterTextChanged(s: android.text.Editable?) = Unit
}
