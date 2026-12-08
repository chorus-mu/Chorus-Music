package pushkar.chorus.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.BrowseEndpoint
import com.music.innertube.pages.MoodAndGenres
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import pushkar.chorus.music.utils.NetworkConnectivityObserver
import pushkar.chorus.music.utils.reportException
import java.io.File
import javax.inject.Inject

@HiltViewModel
class MoodAndGenresViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val moodAndGenres = MutableStateFlow<List<MoodAndGenres>?>(null)

    private val cacheFile: File
        get() = File(context.cacheDir, "mood_and_genres_cache.json")

    init {
        viewModelScope.launch(Dispatchers.IO) {
            loadCachedOrFallback()?.let {
                moodAndGenres.value = it
            }

            if (NetworkConnectivityObserver(context).isCurrentlyConnected()) {
                YouTube
                    .moodAndGenres()
                    .onSuccess { list ->
                        moodAndGenres.value = list
                        saveCache(list)
                    }.onFailure {
                        reportException(it)
                    }
            } else if (moodAndGenres.value == null) {
                moodAndGenres.value = defaultOfflineMoodAndGenres()
            }
        }
    }

    private fun saveCache(list: List<MoodAndGenres>) {
        try {
            val root = JSONArray()
            list.forEach { section ->
                val secObj = JSONObject().put("title", section.title)
                val itemsArr = JSONArray()
                section.items.forEach { item ->
                    itemsArr.put(
                        JSONObject()
                            .put("title", item.title)
                            .put("stripeColor", item.stripeColor)
                            .put("browseId", item.endpoint.browseId)
                            .put("params", item.endpoint.params ?: "")
                    )
                }
                secObj.put("items", itemsArr)
                root.put(secObj)
            }
            cacheFile.writeText(root.toString())
        } catch (_: Exception) {
        }
    }

    private fun loadCachedOrFallback(): List<MoodAndGenres>? {
        return try {
            if (!cacheFile.exists()) return null
            val root = JSONArray(cacheFile.readText())
            List(root.length()) { i ->
                val secObj = root.getJSONObject(i)
                val itemsArr = secObj.getJSONArray("items")
                MoodAndGenres(
                    title = secObj.getString("title"),
                    items = List(itemsArr.length()) { j ->
                        val itemObj = itemsArr.getJSONObject(j)
                        MoodAndGenres.Item(
                            title = itemObj.getString("title"),
                            stripeColor = itemObj.getLong("stripeColor"),
                            endpoint = BrowseEndpoint(
                                browseId = itemObj.getString("browseId"),
                                params = itemObj.optString("params").takeIf { it.isNotEmpty() },
                            ),
                        )
                    },
                )
            }.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun defaultOfflineMoodAndGenres(): List<MoodAndGenres> = listOf(
        MoodAndGenres(
            title = "Moods & moments",
            items = listOf(
                MoodAndGenres.Item("Chill", 0xFF4A7C59L, BrowseEndpoint("FEmusic_moods_and_genres_category")),
                MoodAndGenres.Item("Focus", 0xFF3E5C76L, BrowseEndpoint("FEmusic_moods_and_genres_category")),
                MoodAndGenres.Item("Workout", 0xFFB85042L, BrowseEndpoint("FEmusic_moods_and_genres_category")),
                MoodAndGenres.Item("Party", 0xFF7B4B94L, BrowseEndpoint("FEmusic_moods_and_genres_category")),
                MoodAndGenres.Item("Sleep", 0xFF2B3A67L, BrowseEndpoint("FEmusic_moods_and_genres_category")),
                MoodAndGenres.Item("Feel good", 0xFFD9822BL, BrowseEndpoint("FEmusic_moods_and_genres_category")),
            ),
        ),
        MoodAndGenres(
            title = "Genres",
            items = listOf(
                MoodAndGenres.Item("Pop", 0xFFC85A53L, BrowseEndpoint("FEmusic_moods_and_genres_category")),
                MoodAndGenres.Item("Hip-Hop", 0xFF8C52FFL, BrowseEndpoint("FEmusic_moods_and_genres_category")),
                MoodAndGenres.Item("Rock", 0xFF6B2D5CL, BrowseEndpoint("FEmusic_moods_and_genres_category")),
                MoodAndGenres.Item("Indie & Alternative", 0xFF3B7A57L, BrowseEndpoint("FEmusic_moods_and_genres_category")),
                MoodAndGenres.Item("Electronic", 0xFF0077B6L, BrowseEndpoint("FEmusic_moods_and_genres_category")),
                MoodAndGenres.Item("Classical", 0xFF7F5539L, BrowseEndpoint("FEmusic_moods_and_genres_category")),
            ),
        ),
    )
}
