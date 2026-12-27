package tv.own.owntv.admin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import tv.own.owntv.core.customize.CustomizationStore
import tv.own.owntv.core.database.dao.FavoriteDao
import tv.own.owntv.core.database.dao.MovieDao
import tv.own.owntv.core.database.dao.ProfileDao
import tv.own.owntv.core.database.dao.SeriesDao
import tv.own.owntv.core.database.dao.SourceDao
import tv.own.owntv.core.database.entity.FavoriteEntity
import tv.own.owntv.core.model.MediaType
import java.io.File

/**
 * TV build: headless admin commands, so bulk setup does not have to be driven with the remote.
 *
 * Only the adb shell can send it: the manifest guards the receiver with android.permission.DUMP,
 * which no installed app can hold. Usage (from the Mac):
 *   adb push command.json /sdcard/Android/data/tv.own.owntv/files/admin/command.json
 *   adb shell am broadcast -n tv.own.owntv/.admin.AdminReceiver -a tv.own.owntv.ADMIN
 *   adb shell cat /sdcard/Android/data/tv.own.owntv/files/admin/result.json
 *
 * command.json (ids are the provider's own: Xtream category_id, stream_id, series_id):
 *   { "profile": "Profile 1", "sourceUrlContains": "iptv.example",
 *     "hideCategories": { "LIVE": ["12"], "MOVIE": [], "SERIES": [] },
 *     "showCategories": { ... },
 *     "favorites": { "MOVIE": ["48211"], "SERIES": ["903"] },
 *     "favoriteMoviesByName": ["Patlama Noktası - 2021"] }
 */
class AdminReceiver : BroadcastReceiver(), KoinComponent {

    private val profileDao: ProfileDao by inject()
    private val sourceDao: SourceDao by inject()
    private val customize: CustomizationStore by inject()
    private val favoriteDao: FavoriteDao by inject()
    private val movieDao: MovieDao by inject()
    private val seriesDao: SeriesDao by inject()
    private val importFinalizer: tv.own.owntv.core.sync.ImportFinalizer by inject()
    private val catalogSyncScheduler: tv.own.owntv.core.sync.work.CatalogSyncScheduler by inject()
    private val settings: tv.own.owntv.core.settings.SettingsRepository by inject()
    private val progressDao: tv.own.owntv.core.database.dao.ProgressDao by inject()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        // The app must create this folder itself: one made by adb is owned by the shell and the app
        // cannot open files in it (EACCES). With no command yet, the call just creates it.
        val dir = File(context.getExternalFilesDir(null), "admin").apply { mkdirs() }
        val pending = goAsync()
        scope.launch {
            val result = JSONObject()
            try {
                val command = File(dir, "command.json")
                if (command.exists()) {
                    run(JSONObject(command.readText()), result)
                    command.delete()
                } else {
                    result.put("ready", true)
                }
                result.put("ok", true)
            } catch (e: Exception) {
                Log.e(TAG, "admin command failed", e)
                result.put("ok", false).put("error", e.toString())
            } finally {
                runCatching { File(dir, "result.json").writeText(result.toString(2)) }
                pending.finish()
            }
        }
    }

    private suspend fun run(cmd: JSONObject, out: JSONObject) {
        // { "vodLayout": "SEPARATE" | "CINEMATIC" }: the Movies/Series layout (Settings has the same switch).
        if (cmd.has("vodLayout")) {
            val layout = tv.own.owntv.core.settings.SettingsRepository.VodLayout.valueOf(cmd.getString("vodLayout"))
            settings.setVodLayout(layout)
            out.put("vodLayout", layout.name)
            if (cmd.length() == 1) return
        }
        // { "liveLayout": "SEPARATE" | ... }: the Live TV layout.
        if (cmd.has("liveLayout")) {
            val layout = tv.own.owntv.core.settings.SettingsRepository.LiveLayout.valueOf(cmd.getString("liveLayout"))
            settings.setLiveLayout(layout)
            out.put("liveLayout", layout.name)
            if (cmd.length() == 1) return
        }
        // { "resyncSourceUrlContains": "8097" }: queue the same sync as Settings → Playlists → Resync.
        // Profile-independent, so the Mac can send it alone whenever its library changes.
        if (cmd.has("resyncSourceUrlContains")) {
            val part = cmd.getString("resyncSourceUrlContains")
            val src = sourceDao.getAllOnce().firstOrNull { it.url.contains(part) }
                ?: error("no source whose url contains '$part'")
            val counts = importFinalizer.contentCounts(src.id)
            catalogSyncScheduler.enqueueSync(
                src.id,
                reason = "admin_resync",
                contentTypes = tv.own.owntv.core.sync.SyncContentTypes.enabledOf(src),
                baseItemCount = counts.channels + counts.movies + counts.series,
                forcePrune = true,
            )
            out.put("resyncQueued", src.id)
            if (!cmd.has("profile")) return
        }
        // { "dumpProgress": true }: every saved playback position, read-only (diagnostics).
        if (cmd.optBoolean("dumpProgress")) {
            val rows = JSONArray()
            for (p in progressDao.getAllOnce()) {
                val name = when (p.mediaType) {
                    MediaType.MOVIE -> movieDao.getById(p.itemId)?.name
                    MediaType.EPISODE -> seriesDao.getEpisodeById(p.itemId)?.let { e -> seriesDao.getSeriesById(e.seriesId)?.name + " S" + e.seasonNumber + "E" + e.episodeNumber }
                    else -> null
                }
                rows.put(JSONObject().put("profile", p.profileId).put("type", p.mediaType.name).put("item", p.itemId).put("name", name)
                    .put("pos", p.positionMs / 1000).put("dur", p.durationMs / 1000).put("at", p.updatedAt))
            }
            out.put("progress", rows)
            if (cmd.length() == 1) return
        }
        // { "searchTitles": ["kafes"] }: films and series whose name contains each fragment, read-only,
        // to find the provider's exact title or remote id before adding a favourite.
        cmd.optJSONArray("searchTitles")?.let { arr ->
            val sourceIds = sourceDao.getAllOnce().map { it.id }
            val hits = JSONObject()
            for (q in arr.strings()) {
                val rows = JSONArray()
                movieDao.searchList(q, sourceIds, 20).forEach {
                    rows.put(JSONObject().put("type", "MOVIE").put("source", it.sourceId).put("remoteId", it.remoteId).put("name", it.name))
                }
                seriesDao.searchList(q, sourceIds, 20).forEach {
                    rows.put(JSONObject().put("type", "SERIES").put("source", it.sourceId).put("remoteId", it.remoteId).put("name", it.name))
                }
                hits.put(q, rows)
            }
            out.put("searchTitles", hits)
            if (cmd.length() == 1) return
        }
        val profileName = cmd.getString("profile")
        val profile = profileDao.getAllOnce().firstOrNull { it.name == profileName }
            ?: error("profile '$profileName' not found")
        val urlPart = cmd.getString("sourceUrlContains")
        val source = sourceDao.getAllOnce().firstOrNull { it.url.contains(urlPart) }
            ?: error("no source whose url contains '$urlPart'")
        out.put("profileId", profile.id).put("sourceId", source.id)

        for ((field, hidden) in listOf("hideCategories" to true, "showCategories" to false)) {
            val byType = cmd.optJSONObject(field) ?: continue
            val done = JSONObject()
            for (typeName in byType.keys()) {
                val type = MediaType.valueOf(typeName)
                val keys = byType.getJSONArray(typeName).strings().map { "${source.id}:$it" }
                if (keys.isNotEmpty()) customize.setCategoriesHidden(profile.id, type, keys, hidden)
                done.put(typeName, keys.size)
            }
            out.put(field, done)
        }

        cmd.optJSONObject("favorites")?.let { favs ->
            val added = JSONObject()
            val missing = JSONObject()
            for (typeName in favs.keys()) {
                val type = MediaType.valueOf(typeName)
                val remoteIds = favs.getJSONArray(typeName).strings()
                val found: Map<String, Long> = when (type) {
                    MediaType.MOVIE -> movieDao.findByRemoteIds(source.id, remoteIds).associate { (it.remoteId ?: "") to it.id }
                    MediaType.SERIES -> seriesDao.findSeriesByRemoteIds(source.id, remoteIds).associate { (it.remoteId ?: "") to it.id }
                    else -> error("favorites support MOVIE and SERIES, not $typeName")
                }
                var n = 0
                for ((_, itemId) in found) {
                    if (!favoriteDao.exists(profile.id, type, itemId)) {
                        favoriteDao.add(FavoriteEntity(profileId = profile.id, mediaType = type, itemId = itemId))
                        n++
                    }
                }
                added.put(typeName, n)
                missing.put(typeName, JSONArray(remoteIds.filterNot { it in found }))
            }
            out.put("favoritesAdded", added).put("favoritesNotFound", missing)
        }

        // { "favoriteMoviesByName": ["Patlama Noktası - 2021"] }: exact title as the provider names it,
        // for when the stream id is not at hand.
        cmd.optJSONArray("favoriteMoviesByName")?.let { arr ->
            val missing = JSONArray()
            var n = 0
            for (name in arr.strings()) {
                val movie = movieDao.findByName(source.id, name) ?: run { missing.put(name); null } ?: continue
                if (!favoriteDao.exists(profile.id, MediaType.MOVIE, movie.id)) {
                    favoriteDao.add(FavoriteEntity(profileId = profile.id, mediaType = MediaType.MOVIE, itemId = movie.id))
                    n++
                }
            }
            out.put("favoriteMoviesByNameAdded", n).put("favoriteMoviesByNameNotFound", missing)
        }
    }

    private fun JSONArray.strings(): List<String> = List(length()) { getString(it) }

    private companion object {
        const val ACTION = "tv.own.owntv.ADMIN"
        const val TAG = "TvAdmin"
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
