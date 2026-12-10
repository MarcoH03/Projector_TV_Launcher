package com.marcoh03.projectorlauncher

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.marcoh03.projectorlauncher.cinema.CinemaApi
import com.marcoh03.projectorlauncher.cinema.ContinueItem
import com.marcoh03.projectorlauncher.cinema.Discovery
import com.marcoh03.projectorlauncher.data.AppInfo
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.data.Prefs
import com.marcoh03.projectorlauncher.data.Storage
import com.marcoh03.projectorlauncher.data.Volume
import com.marcoh03.projectorlauncher.inputs.Inputs
import com.marcoh03.projectorlauncher.inputs.SourceInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The screens of the launcher. Back goes to the previous one. */
sealed interface Screen {
    data object Home : Screen
    data object AllApps : Screen
    data object Inputs : Screen
    data class Files(val path: String?) : Screen
    data class Image(val paths: List<String>, val index: Int) : Screen
    data object Mirroring : Screen
    data object Settings : Screen
    data object DeviceInfo : Screen
    data object CinemaSetup : Screen
    data object Health : Screen
}

data class CinemaStatus(
    val url: String? = null,
    /** null = checking, true = answering, false = not reachable. */
    val online: Boolean? = null,
    val name: String? = null,
    val continueWatching: List<ContinueItem> = emptyList(),
)

/** What the home screen shows; refreshed when the launcher comes back to the front. */
class LauncherState(private val context: Context) {
    val prefs = Prefs.get(context)
    var apps by mutableStateOf<List<AppInfo>>(emptyList()); internal set
    var volumes by mutableStateOf<List<Volume>>(emptyList()); internal set
    var inputs by mutableStateOf<List<SourceInput>>(emptyList()); internal set
    var cinema by mutableStateOf(CinemaStatus()); internal set
    /** A USB drive was just plugged in: the home screen offers to open it. */
    var newDrive by mutableStateOf<Volume?>(null)

    /** Goes up each time the remote's Home button is pressed on the home screen (scroll to the top). */
    var homeTick by mutableStateOf(0)

    val stack = mutableStateListOf<Screen>(Screen.Home)
    val screen get() = stack.last()
    fun push(s: Screen) { stack.add(s) }
    fun pop(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex); homeTick++ }

    /** Apps shown on the home screen: favourites in order, or every app until some are chosen. */
    fun homeApps(): List<AppInfo> {
        val byPkg = apps.associateBy { it.packageName }
        val favs = prefs.favorites.mapNotNull { byPkg[it] }
        if (favs.isNotEmpty()) return favs
        val hidden = prefs.hiddenApps
        return apps.filter { it.packageName !in hidden }
    }

    fun toggleFavorite(pkg: String) {
        val f = prefs.favorites
        prefs.favorites = if (pkg in f) f - pkg else f + pkg
    }

    fun moveFavorite(pkg: String, by: Int) {
        val f = prefs.favorites.toMutableList()
        val i = f.indexOf(pkg)
        val j = (i + by).coerceIn(0, f.lastIndex)
        if (i < 0 || i == j) return
        f.removeAt(i); f.add(j, pkg)
        prefs.favorites = f
    }

    fun toggleHidden(pkg: String) {
        val h = prefs.hiddenApps
        prefs.hiddenApps = if (pkg in h) h - pkg else h + pkg
    }

    suspend fun refreshApps() {
        apps = withContext(Dispatchers.IO) { Apps.load(context) }
    }

    suspend fun refreshVolumes(announce: Boolean = false) {
        val before = volumes.map { it.path }.toSet()
        volumes = withContext(Dispatchers.IO) { Storage.volumes(context) }
        if (announce) newDrive = volumes.firstOrNull { it.removable && it.path !in before }
        if (newDrive != null && volumes.none { it.path == newDrive?.path }) newDrive = null
    }

    fun refreshInputs() {
        inputs = Inputs.list(context)
    }

    suspend fun refreshCinema() {
        val url = prefs.cinemaUrl ?: run { cinema = CinemaStatus(); return }
        if (cinema.url != url) cinema = CinemaStatus(url = url)
        cinema = try {
            val api = CinemaApi(url)
            val status = api.status()
            val library = api.library()
            CinemaStatus(url, true, Discovery.nameFrom(status, url.substringAfter("://").substringBefore(':')),
                ContinueItem.parse(library.optJSONArray("continueWatching")))
        } catch (_: Exception) {
            cinema.copy(online = false)
        }
    }
}
