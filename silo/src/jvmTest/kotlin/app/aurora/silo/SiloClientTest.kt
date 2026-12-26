package app.aurora.silo

import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class SiloClientTest {
    private val server = MockWebServer()
    private val store = InMemorySessionStore("aurora-test")
    private val client = SiloClient(store, ClientInfo("Living room", version = "test"))
    private val seen = mutableListOf<RecordedRequest>()
    private var accessValid = "AT1"
    private var refreshAnswer = 200
    private var progressAnswer = 200
    /** Set to serve /catalog/query in pages, by cursor "1", "2" and so on. */
    private var queryPages: List<String>? = null
    /**
     * Set to serve /catalog/query as Silo does, from this many titles: each cursor is signed over
     * the question and its page size, and is refused (400) under any other. Every third title is rated R.
     */
    private var signedTitles: Int? = null
    /** When set, Silo refuses every start with this terminal. */
    private var startRefusal: String? = null
    /** When set, Silo refuses a start which asks for one file and no other, with this terminal, and plays file 72 otherwise. */
    private var keepFileRefusal: String? = null
    /** Silo answers a start with lossless surround converted in a stream it makes, until a Dolby track is asked for. */
    private var surroundFirst = false
    private fun surroundPlan(delivery: String, reason: String, track: Int) = """{"protocol_version":3,"outcome":"playable","server_features":[],"session_id":"S$track","playback_plan":{"session_id":"S$track","plan_id":"plan-s$track","plan_attempt_key":"v3:key-s$track","delivery":"$delivery","decision_reason":"$reason","effective_media_file_id":"72","stream":{"url":"/playback/x/S$track","protocol":"${if (delivery == "original_http") "http" else "hls"}","headers":{},"header_refresh":"none"},"timeline":{"player_start_seconds":0,"timeline_offset_seconds":0,"can_seek_anywhere":true},"selected_tracks":{"audio":{"id":"file:72:audio:$track","index":$track}},"transformations":[]}}"""

    private val strictQuery = mapOf(
        "/api/v2/calendar" to setOf("start", "end", "filter", "timezone", "library_id"),
        "/api/v2/catalog/box-sets" to setOf("q", "library_id", "limit"),
        "/api/v2/catalog/people" to setOf("q", "limit", "media_scope"),
        "/api/v2/requests/search" to setOf("q", "media_type", "page"),
    )

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    @Before
    fun up() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                seen += request
                val path = request.url.encodedPath
                val body = request.body?.utf8() ?: ""
                if (path != "/api/v2/auth/login" && path != "/api/v2/auth/refresh" && !path.startsWith("/api/v2/auth/device") &&
                    request.headers["Authorization"] != "Bearer $accessValid"
                ) return json("""{"type":"https://silo/problems/unauthorized","title":"Unauthorized","status":401}""", 401)
                // Silo refuses a query parameter an endpoint does not name (422). These two take no artwork sizes.
                strictQuery[path]?.let { known ->
                    val extra = request.url.queryParameterNames - known
                    if (extra.isNotEmpty()) return json("""{"title":"Unprocessable Entity","status":422,"detail":"validation failed","errors":[{"message":"unexpected property","location":"query.${extra.first()}"}]}""", 422)
                }
                return when (path) {
                    "/api/v2/auth/login" ->
                        if ("\"temp\"" in body) json("""{"access_token":"AT1","refresh_token":"RT1","expires_in":900,"user":{"id":"2","username":"gran","role":"user","password_change_required":true}}""")
                        else if ("\"pw\"" in body) json("""{"access_token":"AT1","refresh_token":"RT1","expires_in":900,"user":{"id":"1","username":"robin","role":"admin","extra":"ignored"}}""")
                        else json("""{"title":"Unauthorized","detail":"Wrong username or password.","status":401}""", 401)
                    "/api/v2/auth/refresh" -> if (refreshAnswer != 200) json("""{"title":"No","status":$refreshAnswer}""", refreshAnswer)
                        else json("""{"access_token":"AT2","refresh_token":"RT2","expires_in":900}""").also { accessValid = "AT2" }
                    "/api/v2/auth/device/start" -> json("""{"device_code":"dc","user_code":"48217730","verification_uri":"http://s/activate","verification_uri_complete":"http://s/activate?code=48217730","expires_in":900,"interval":5,"client_purpose":"device_login","device_name":"x","device_platform":"firetv","expires_at":"t","match_code":"m","temporary":false}""", 201)
                    "/api/v2/auth/device/poll" -> json("""{"status":"approved","opened":true,"poll_after":5,"profile_id":"","profile_token":"","temporary":false,"tokens":{"access_token":"AT1","refresh_token":"RT1","expires_in":900}}""")
                    "/api/v2/profiles" -> json("""{"items":[{"id":"7","name":"Robin","has_pin":true,"auto_skip_intro":true,"created_at":"x"}],"avatar_upload_enabled":true}""")
                    "/api/v2/home/sections" -> json("""{"sections":[{"id":"cw","title":"Continue watching","section_type":"continue_watching","featured":false,"customized":false,"is_custom":false,"item_limit":20,"total_count":1,
                        "items":[{"content_id":"e1","type":"episode","title":"Pilot","series_id":"s1","series_title":"Show","season_number":1,"episode_number":1,"position_seconds":600,"duration_seconds":2400,"genres":[],"keywords":[],"status":"available"}]}]}""")
                    "/api/v2/playback/capabilities" -> json("""{"state":"available","allowed":true,"installation_id":"inst","protocol_versions":[3],"features":["playback_plan_v3","playback_plan_summary_v1","buffering_quality_v1"],"deliveries":[],"revision":"r"}""")
                    "/api/v2/watch/m1" -> json("""{"content_id":"m1","type":"movie","title":"Film","subtitles":[],"versions":[{"file_id":"55","audio_tracks":[{"codec":"eac3","language":"eng","channels":6}],"intro":{"start_seconds":10,"end_seconds":70,"source":"scanner","confidence":0.92,"algorithm":"chromaprint:v4"},"credits":{"start_seconds":5000,"end_seconds":5400,"source":"manual"}}],"user_data":{"position_seconds":120,"played":false,"in_progress_count":0,"unplayed_count":0,"watched_count":0}}""")
                    "/api/v2/watch/m2" -> json("""{"content_id":"m2","type":"movie","title":"Two Files","subtitles":[],"versions":[
                        {"file_id":"71","resolution":"2160p","hdr":true,"audio_tracks":[{"codec":"eac3","language":"eng","channels":6}]},
                        {"file_id":"72","resolution":"1080p","audio_tracks":[{"codec":"truehd","language":"eng","channels":8,"default":true},{"codec":"ac3","language":"eng","channels":6}]}],
                        "user_data":{"position_seconds":0,"played":false,"in_progress_count":0,"unplayed_count":0,"watched_count":0}}""")
                    "/api/v2/playback/start" -> if (surroundFirst) json(if ("\"audio_track_index\":1" in body) surroundPlan("original_http", "direct_play", 1) else surroundPlan("server_remux_hls", "surround_bitstream_conversion", 0), 201)
                        else if (keepFileRefusal != null && "\"allow_alternate_versions\":false" in body) json("""{"protocol_version":3,"outcome":"terminal","server_features":[],"terminal":$keepFileRefusal}""")
                        else if (keepFileRefusal != null) json("""{"protocol_version":3,"outcome":"playable","server_features":[],"session_id":"S1","playback_plan":{"session_id":"S1","plan_id":"plan-0001","plan_attempt_key":"v3:key-one","delivery":"original_http","stream":{"url":"/playback/original/S1?st=x","headers":{}},"timeline":{"player_start_seconds":0,"timeline_offset_seconds":0,"can_seek_anywhere":true},"effective_recipe":{"bitrate_kbps":38000,"audio_codec":"ac3","audio_channels":6},"selected_tracks":{"audio":{"id":"file:72:audio:1","index":1}},"requested_media_file_id":"71","effective_media_file_id":"72","transformations":[]}}""", 201)
                        else startRefusal?.let { json("""{"protocol_version":3,"outcome":"terminal","server_features":[],"terminal":$it}""") } ?: json("""{"protocol_version":3,"outcome":"playable","server_features":[],"session_id":"S1","playback_plan":{"session_id":"S1","plan_id":"plan-0001","plan_attempt_key":"v3:key-one","delivery":"server_transcode_hls","stream":{"url":"/playback/transcode/S1/master.m3u8?st=x","protocol":"hls","headers":{},"header_refresh":"none"},"timeline":{"player_start_seconds":0,"timeline_offset_seconds":300,"can_seek_anywhere":false,"seek_window_start_seconds":300,"seek_window_end_seconds":2000},"available_qualities":[{"label":"1080p","display_name":"1080p","bitrate_kbps":20000,"preserves_source":false},{"label":"720p","bitrate_kbps":8000,"preserves_source":false}],"effective_recipe":{"bitrate_kbps":22120},"selected_tracks":{"audio":{"id":"file:55:audio:0","index":0}},"transformations":[]}}""", 201)
                    "/api/v2/playback/S1/replan" -> json("""{"outcome":"playable","session_id":"S1","playback_plan":{"session_id":"S1","plan_id":"plan-0002","plan_attempt_key":"v3:key-two","delivery":"server_transcode_hls","stream":{"url":"/playback/transcode/S1/master.m3u8?st=y","protocol":"hls","headers":{}},"timeline":{"player_start_seconds":0,"timeline_offset_seconds":600},"effective_recipe":{"bitrate_kbps":12000}}}""")
                    "/api/v2/audio-prefs/s1", "/api/v2/subtitle-prefs/s1" -> json("{}")
                    "/api/v2/notifications/preferences" -> if (request.method == "PUT") json("""{"profile_id":"p","enabled":true,"notify_next_up":false}""")
                        else json("""{"profile_id":"p","enabled":true,"notify_next_up":true}""")
                    "/api/v2/capabilities/not-interested", "/api/v2/capabilities/title-allowances" -> json("""{"revision":"1","state":"available","allowed":true}""")
                    "/api/v2/not-interested" -> json("""{"items":[{"content_id":"m9","type":"movie","title":"Hidden One"}],"page":{"has_more":false}}""")
                    "/api/v2/catalog/items/m1/title-allowances" -> json("""{"items":[{"profile_id":"2","name":"Emma","max_content_rating":"PG","max_advisory_age":10,"state":"above_limit"},{"profile_id":"3","name":"Sam","max_content_rating":"","max_advisory_age":null,"state":"within_limits"}]}""")
                    "/api/v2/profiles/2/allowed-titles/m1" -> MockResponse.Builder().code(204).build()
                    "/api/v2/issues/status" -> json("""{"state":"available","allowed":true,"categories":["video","audio","subtitles","metadata","version","other","smell"],"comments_supported":true,"shared_with_tracker":true,"tracker_categories":["metadata"]}""")
                    "/api/v2/issues" -> if (request.method == "GET") json("""{"items":[
                        {"id":"r1","issue_id":"i1","status":"open","category":"audio","receipt":false,"target":{"kind":"episode","content_id":"e1","series_id":"s1","season_number":2,"episode_number":3,"title":"Show","episode_title":"Thaw"},"version":null,"description":"Out of sync with the picture","playback_attached":true,"comments_shared_with_tracker":false,"created_at":"2026-12-02T20:14:00Z","updated_at":"2026-12-04T09:02:00Z","resolved_at":null},
                        {"id":"r0","issue_id":"i0","status":"dismissed","category":"smell","receipt":true,"target":{"kind":"movie","content_id":""},"version":null,"description":"","playback_attached":false,"comments_shared_with_tracker":false,"created_at":"2026-10-02T19:00:00Z","updated_at":"2026-10-05T19:00:00Z","resolved_at":"2026-10-05T19:00:00Z"}],"page":{"has_more":false}}""")
                        else json("""{"id":"r1","issue_id":"i1","status":"open","category":"audio","receipt":false}""", 201)
                    "/api/v2/issues/r1" -> if (request.method == "DELETE") MockResponse.Builder().code(204).build()
                        else json("""{"id":"r1","issue_id":"i1","status":"open","category":"audio","receipt":false,"target":{"kind":"episode","content_id":"e1","title":"Show"},"description":"Out of sync","created_at":"2026-12-02T20:14:00Z","updated_at":"2026-12-04T09:02:00Z","resolved_at":null,
                        "activity":[{"id":"a0","kind":"status","author":"system","body":"","status_to":"open","created_at":"x"},{"id":"a1","kind":"comment","author":"admin","author_name":"Alex","body":"New copy tonight.","created_at":"y"},{"id":"a2","kind":"comment","author":"you","body":"Thanks","created_at":"z"}]}""")
                    "/api/v2/issues/r1/resolve" -> json("""{"id":"r1","issue_id":"i1","status":"resolved","category":"audio","receipt":false,"target":{"kind":"episode","content_id":"e1","title":"Show"},"created_at":"x","updated_at":"y","resolved_at":"y"}""")
                    "/api/v2/playback/route-events" -> MockResponse.Builder().code(202).build()
                    "/api/v2/playback/S1/progress" -> if (progressAnswer == 200) json("""{"outcome":"accepted"}""") else json("""{"title":"Gone","status":$progressAnswer}""", progressAnswer)
                    "/api/v2/playback/S1" -> json("""{"outcome":"accepted"}""")
                    "/api/v2/watched/m1" -> MockResponse.Builder().code(204).build()
                    "/api/v2/catalog/query" -> signedTitles?.let { total ->
                        val asked = kotlinx.serialization.json.Json.parseToJsonElement(body).jsonObject
                        val signature = asked.filterKeys { it != "cursor" && it != "seek" }.toSortedMap().toString().hashCode().toString()
                        val cursor = asked["cursor"]?.jsonPrimitive?.content
                        if (cursor != null && cursor.substringAfter('.') != signature) return json("""{"type":"https://silo.example/problems/invalid_cursor","title":"Invalid cursor","status":400,"detail":"The cursor is malformed, tampered with, or belongs to a different query."}""", 400)
                        val from = cursor?.substringBefore('.')?.toInt() ?: 0
                        val to = minOf(total, from + asked.getValue("limit").jsonPrimitive.content.toInt())
                        val items = (from until to).joinToString(",") { """{"content_id":"q$it","type":"movie","title":"Q$it","genres":["Animation"],"content_rating":"${if (it % 3 == 0) "R" else "U"}"}""" }
                        json("""{"items":[$items],"page":{"has_more":${to < total},"next_cursor":"$to.$signature"}}""")
                    } ?: queryPages?.let { pages ->
                        json(pages[Regex("\"cursor\":\"(\\d+)\"").find(request.body!!.utf8())?.groupValues?.get(1)?.toInt() ?: 0])
                    } ?: json("""{"items":[],"page":{"has_more":false}}""")
                    "/api/v2/profile/sections/settings" -> json("""{"items":[{"id":"s-continue","section_type":"continue_watching","title":"Keep watching","default_title":"Continue Watching","featured":false,"item_limit":20,"hidden":true,"is_custom":false,"customized":true,"position":0},{"id":"u-gems","section_type":"hidden_gems","title":"Hidden gems","default_title":"","featured":false,"item_limit":12,"hidden":false,"is_custom":true,"customized":false,"position":1,"config":{"library_ids":[3]}}]}""")
                    "/api/v2/profile/sections" -> if (request.method == "PUT") MockResponse.Builder().code(204).build()
                        else json("""{"items":[{"id":"o-1","section_id":"s-continue","position":2,"hidden":true,"removed":false,"section_type":"","title":"Keep watching","is_user_added":false}]}""")
                    "/api/v2/requests/search" -> json("""{"page":1,"total_pages":1,"total_results":1,"results":[{"tmdb_id":949,"media_type":"movie","title":"Heat","year":1995,"poster_path":"/p.jpg","availability":"unavailable","popularity":1.0,"request":{"requestable":true,"following":false,"requested_by_viewer":false},"in_watchlist":false},
                        {"tmdb_id":950,"media_type":"series","title":"Heat Wave","year":2024,"availability":"missing","request":{"status":"downloading","state":"processing","requestable":false,"reason":"already_requested","request_id":"rq7","following":true,"requested_by_viewer":true,"download":{"phase":"downloading","percent":40}},"in_watchlist":false}]}""")
                    "/api/v2/settings/subtitle-appearance/effective" -> json("""{"key":"subtitle_appearance","profile_id":"p","global_value":"{}","effective_value":"{\"fontSize\":\"xxlarge\"}","has_device_override":true}""")
                    // 450 titles served 200 a page, the most Silo allows; a bigger limit is a 422 there.
                    "/api/v2/catalog" -> {
                        val limit = request.url.queryParameter("limit")!!.toInt()
                        val cursor = request.url.queryParameter("cursor")
                        if (limit > 200) json("""{"title":"Unprocessable","status":422}""", 422)
                        // As on Silo, a cursor belongs to the page size it was made under.
                        else if (cursor != null && cursor.substringAfter('.') != "$limit") json("""{"type":"https://silo.example/problems/invalid_cursor","title":"Invalid cursor","status":400}""", 400)
                        else {
                            val from = cursor?.substringBefore('.')?.toInt() ?: 0
                            val to = minOf(450, from + limit)
                            val items = (from until to).joinToString(",") { """{"content_id":"m$it","type":"movie","title":"T$it","genres":[],"keywords":[]}""" }
                            json("""{"items":[$items],"page":{"has_more":${to < 450},"next_cursor":"$to.$limit"}}""")
                        }
                    }
                    "/api/v2/collections/server" -> json("""{"libraries":[{"library_id":"1","library_name":"Films","total_count":1,"collections":[{"id":"c9","title":"Oscar Winners","poster_url":"","item_count":12,"poster_is_collage":false}]}]}""")
                    "/api/v2/recommendations/watch-tonight" -> json("""{"is_cold":false,"items":[{"content_id":"m1","type":"movie","title":"Film","watch_tonight_source":"continue_watching","genres":[],"keywords":[]}]}""")
                    "/api/v2/recommendations/watch-tonight/cards" -> json("""{"items":[{"content_id":"m2","type":"movie","title":"Two","watch_tonight_source":"recommendation","cast":[{"name":"A"}]}],"has_more":true,"paging_limited":false,"is_cold":true}""")
                    "/api/v2/shuffles/capabilities" -> json("""{"allowed":true,"revision":"1","state":"available","scope_kinds":["library","series","season"]}""")
                    "/api/v2/shuffles" -> json("""{"id":"sh1","scope":{"kind":"series","id":"s1","title":"Show"},"current":{"content_id":"e3","type":"episode","title":"Three"},"next":{"content_id":"e7","type":"episode","title":"Seven"},"created_at":"t","updated_at":"t"}""", 201)
                    "/api/v2/shuffles/sh1/advance" -> json("""{"id":"sh1","scope":{"kind":"series","id":"s1","title":"Show"},"current":{"content_id":"e7","type":"episode","title":"Seven"},"next":{"content_id":"e2","type":"episode","title":"Two"},"created_at":"t","updated_at":"t"}""")
                    "/api/v2/recommendations/for-you/rows" -> json("""{"items":[{"type":"cluster","title":"Because You Enjoy Crime","kind":"cluster","key":"0","items":[{"content_id":"m3","type":"movie","title":"Three"}]},{"type":"similar_users_liked","title":"Similar Users Liked","items":[]}]}""")
                    "/api/v2/progress/capabilities" -> json("""{"allowed":true,"revision":"1","state":"available","clear_resume_position":true,"mark_watched_records_rewatch":true}""")
                    "/api/v2/sync/progress" -> json("""{"items":[{"index":0,"media_item_id":"m1","status":"success"},{"index":1,"media_item_id":"gone","status":"failure","failure":{"type":"not_found"}}],"summary":{"total":2,"succeeded":1,"failed":1}}""")
                    "/api/v2/progress/m1/position" -> MockResponse.Builder().code(204).build()
                    "/api/v2/settings/values/effective" -> json("""{"revision":4,"items":[{"key":"catalog.hide_unwatched_episode_images","value":true,"source":"profile","definition_revision":17},{"key":"playback.intro_skip_mode","value":"never","source":"profile","definition_revision":7}]}""")
                    "/api/v2/history" -> json("""{"items":[{"content_id":"m4","type":"movie","title":"Four","watch":{"media_item_id":"m4","watched_at":"2026-12-07T21:00:00Z","duration_seconds":5400,"completed":true}}],"page":{"has_more":false}}""")
                    "/api/v2/history/remove" -> json("""{"removed":1}""")
                    "/api/v2/notifications/capabilities" -> json("""{"allowed":true,"state":"available","in_app":{"enabled":true}}""")
                    "/api/v2/notifications" -> json("""{"items":[{"id":"n1","type":"episode.available","created_at":"t","series_id":"s1","series_title":"Show","season_number":1,"episode_number":3}],"page":{"has_more":false},"read_cutoff":"c9"}""")
                    "/api/v2/notifications/unread-count" -> json("""{"count":2}""")
                    "/api/v2/notifications/read-all" -> MockResponse.Builder().code(204).build()
                    "/api/v2/settings/values/catalog.show_advisory_age" -> json("""{"key":"catalog.show_advisory_age","value":true}""")
                    "/api/v2/calendar" -> json("""{"events":[{"date":"2026-12-10","items":[{"content_id":"e9","type":"episode","title":"Show","series_id":"s1","season_number":2,"episode_number":1,"air_date":"2026-12-09","air_at":"2026-12-10T02:00:00Z","local_air_date":"2026-12-10","watched":false,"badges":["season_premiere"]}]}]}""")
                    "/api/v2/catalog/box-sets" -> json("""{"items":[{"id":"1241","library_id":"L1","title":"Harry Potter Box Set","movie_count":8,"played_count":3}]}""")
                    "/api/v2/catalog/box-sets/1241" -> json("""{"id":"1241","library_id":"L1","title":"Harry Potter Box Set","movie_count":8,"played_count":3,"items":[{"content_id":"m1","type":"movie","title":"One"}]}""")
                    "/api/v2/catalog/people" -> json("""{"items":[{"id":"p7","name":"Jean-Luc Picard","photo_url":"/p.jpg"}]}""")
                    "/api/v2/catalog/items/m1/collections" -> json("""{"items":[{"id":"c9","title":"Oscar Winners","item_count":12,"source":"library","library_id":"1"}],"preview_items":[{"content_id":"m2","type":"movie","title":"Two"}]}""")
                    "/api/v2/collections/capabilities" -> json("""{"imports":false,"contains_item":true}""")
                    "/api/v2/collections" -> json("""{"items":[{"id":"u1","name":"Rainy days","collection_type":"manual","item_count":4,"contains":false},{"id":"u2","name":"Synced","collection_type":"mdblist","item_count":9}]}""")
                    "/api/v2/collections/u1/items/m1" -> MockResponse.Builder().code(204).build()
                    "/api/v2/notifications/series/s1/mute" -> MockResponse.Builder().code(204).build()
                    "/api/v2/recommendations/taste-seed" -> json("""{"added":2}""")
                    "/api/v2/subtitles/f1/sync/stored-5" -> MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").addHeader("ETag", "\"v3\"")
                        .body("""{"key":"stored-5","media_file_id":"f1","timing":{"offset_ms":0,"scale":1},"sync":{"id":"j","status":"no_match","trigger":"manual"}}""").build()
                    "/api/v2/subtitles/f1/sync/stored-5/timing" -> json("""{"subtitle":{"key":"stored-5","media_file_id":"f1","timing":{"offset_ms":500,"scale":1}}}""")
                    "/api/v2/playback/bandwidth-probe" -> MockResponse.Builder().code(200).addHeader("Content-Type", "application/octet-stream")
                        .addHeader("Silo-Connection-Receipt", "rcpt").body(okio.Buffer().write(ByteArray(300_000) { (it * 31).toByte() })).build()
                    "/api/v2/requests" -> json("""{"id":"rq1","tmdb_id":949,"media_type":"movie","title":"Heat","outcome":"active"}""", 201)
                    "/api/v2/playback/bandwidth-probe/results" -> MockResponse.Builder().code(204).build()
                    "/api/v2/sections/recipes" -> json("""{"categories":[{"category":"discovery","recipes":[{"type":"hidden_gems","category":"discovery","presets":[{"key":"gems","display_name":"Hidden Gems","icon":"gem","description_short":"Well rated, rarely watched.","default_params":{"min_rating":7}}],"avoid_duplicates":true,"supports_rotation":false,"admin_only":false},{"type":"admin_curated_list","category":"discovery","presets":[{"key":"staff","display_name":"Staff Picks","icon":"star","description_short":"","default_params":{}}],"avoid_duplicates":false,"supports_rotation":false,"admin_only":true}]}]}""")
                    "/api/v2/requests/detail/series/77" -> json("""{"media_type":"series","tmdb_id":77,"title":"Show","genres":[],"production_companies":[],"networks":[],"cast":[],"creators":[],"recommendations":[],"availability":"missing","in_watchlist":false,
                        "request":{"requestable":false,"reason":"already_requested","request_id":"rq9","following":false,"requested_by_viewer":false},
                        "seasons":[{"season_number":1,"episode_count":8,"availability":"available","requested":false},{"season_number":2,"name":"Book Two","episode_count":8,"availability":"partial","requested":true},{"season_number":3,"episode_count":6,"availability":"missing","requested":false}]}""")
                    "/api/v2/requests/discover" -> json("""{"items":[{"key":"trending_movies","title":"Trending Movies","page":1,"total_pages":20,"total_results":400,
                        "results":[{"tmdb_id":949,"media_type":"movie","title":"Heat","year":1995,"availability":"missing","request":{"requestable":true,"following":false,"requested_by_viewer":false},"in_watchlist":false},
                                   {"tmdb_id":603,"media_type":"movie","title":"The Matrix","availability":"available","library_content_id":"m9","request":{"requestable":false,"following":false,"requested_by_viewer":false},"in_watchlist":true}]},
                        {"key":"x1","title":"Danish Crime","page":1,"total_pages":1,"total_results":0,"results":[]}],"row_order":["trending_movies","x1"]}""")
                    "/api/v2/requests/follows/series/77" -> json("""{"requestable":false,"request_id":"rq9","following":true,"requested_by_viewer":false}""")
                    "/api/v2/requests/status" -> json("""{"allowed":true,"state":"available","requests_enabled":true,"watchlist_titles_supported":true}""")
                    "/api/v2/watchlist/titles" -> json("""{"items":[{"media_type":"movie","tmdb_id":949,"title":"Heat","year":1995,"poster_path":"/h.jpg","added_at":"2026-01-02T03:04:05.000Z","status":"active","request":{}}],"next_cursor":null}""")
                    "/api/v2/watchlist/titles/movie/949" -> json("""{"media_type":"movie","tmdb_id":949,"added_at":"2026-01-02T03:04:05.000Z","request":{}}""")
                    else -> json("""{"title":"Not found","status":404}""", 404)
                }
            }
        }
        server.start()
    }

    @After
    fun down() = server.close()

    private val base get() = server.url("/").toString().trimEnd('/')

    @Test
    fun largeBrowsesArePagedAndCollectionsRead() = runTest {
        client.login(base, "robin", "pw")
        val page = client.browse(BrowseQuery(libraryId = "1", sort = "-added_at", limit = 1000))
        assertEquals(450, page.items.size)
        assertEquals("m449", page.items.last().id)
        assertTrue(seen.filter { it.url.encodedPath == "/api/v2/catalog" }.all { it.url.queryParameter("limit")!!.toInt() == 200 })
        // A size that is no multiple of the page: every page still asks for 200, and the answer is cut to size.
        assertEquals(250, client.browse(BrowseQuery(libraryId = "1", sort = "-added_at", limit = 250)).items.size)
        val c = client.serverCollections().libraries.single()
        assertEquals("1", c.libraryId)
        assertEquals("Oscar Winners", c.collections.single().title)
    }

    @Test
    fun watchTonightShuffleRowsProgressAndSettings() = runTest {
        client.login(base, "robin", "pw")
        assertEquals("continue_watching", client.watchTonight().items.single().watchTonightSource)
        val cards = client.watchTonightCards("discover", listOf("x1", "x2"))
        assertTrue(cards.isCold && cards.hasMore)
        val q = seen.last().url
        assertEquals("discover", q.queryParameter("mode"))
        assertEquals(listOf("x1", "x2"), q.queryParameterValues("exclude_ids"))
        assertEquals(setOf("library", "series", "season"), client.shuffleKinds())
        val sh = client.startShuffle("series", "s1")
        assertEquals("e3", sh.current.id)
        assertTrue(seen.last().body!!.utf8().contains(""""scope":{"kind":"series","id":"s1"}"""))
        assertEquals("e7", client.advanceShuffle("sh1", "e3").current.id)
        assertTrue(seen.last().body!!.utf8().contains(""""from_content_id":"e3""""))
        // Empty rows never reach Home.
        assertEquals(listOf("Because You Enjoy Crime"), client.forYouRows().map { it.title })
        assertTrue(client.canClearProgress())
        client.clearProgress("m1")
        assertEquals("DELETE", seen.last().method)
        val v = client.profileSettings(listOf("catalog.hide_unwatched_episode_images", "playback.intro_skip_mode"))
        assertEquals(listOf("catalog.hide_unwatched_episode_images", "playback.intro_skip_mode"), seen.last().url.queryParameterValues("keys"))
        assertEquals("true", v.getValue("catalog.hide_unwatched_episode_images").toString())
        assertEquals("tv", seen.last().headers["X-Silo-Client-Family"])
    }

    @Test
    fun historyNotificationsAndSettingsWrites() = runTest {
        client.login(base, "robin", "pw")
        val h = client.watchHistory(null, 40).items.single()
        assertEquals("2026-12-07T21:00:00Z", h.watch?.watchedAt)
        assertTrue(h.watch!!.completed)
        client.removeFromHistory("s1", "series")
        assertEquals("POST", seen.last().method)
        assertEquals("""{"targets":[{"content_id":"s1","scope":"series"}]}""", seen.last().body!!.utf8())
        assertTrue(client.notificationsOn())
        val page = client.notifications(false, null)
        assertEquals("all", seen.last().url.queryParameter("status"))
        assertTrue(page.items.single().unread)
        assertEquals(2, client.unreadNotifications())
        client.markAllNotificationsRead(page.readCutoff)
        assertEquals("""{"through":"c9"}""", seen.last().body!!.utf8())
        client.saveProfileSetting("catalog.show_advisory_age", kotlinx.serialization.json.JsonPrimitive(true))
        assertEquals("PUT", seen.last().method)
        assertEquals("profile", seen.last().url.queryParameter("scope"))
        assertEquals("""{"value":true}""", seen.last().body!!.utf8())
    }

    /**
     * Fire TV Cube, 0.37.4: Coming Up answered "Silo refused this request (422)" on every chip.
     * Silo refuses a query parameter an endpoint does not name, and the calendar names no artwork
     * sizes. The server here refuses the same way, so the test below fails if one is sent again.
     */
    @Test
    fun theCalendarIsAskedOnlyWhatItTakes() = runTest {
        client.login(base, "robin", "pw")
        client.calendar("2026-12-09", "2026-12-31", "watchlist", "Europe/Dublin")
        assertEquals(setOf("start", "end", "filter", "timezone"), seen.last().url.queryParameterNames)
        client.searchBoxSets("potter")
        assertEquals(setOf("q", "limit"), seen.last().url.queryParameterNames)
    }

    /** Fire TV Cube, 0.37.4: "shr" listed people and no title, and "shre" put Shrek fourth. */
    @Test
    fun titlesThatStartWithWhatWasTypedComeFirst() {
        fun t(id: String, title: String) = Item(id, type = "movie", title = title)
        val served = listOf(t("1", "Fresh"), t("2", "The Shrink Next Door"), t("3", "Shrek"), t("4", "Honey, I Shrunk the Kids"), t("3", "Shrek"))
        assertEquals(listOf("2", "3", "4", "1"), rankSearch("shr", served).map { it.id })
        assertEquals("nothing typed keeps Silo's order", listOf("1", "2", "3", "4"), rankSearch(" ", served).map { it.id })
    }

    @Test
    fun calendarBoxSetsPeopleCollectionsAndTiming() = runTest {
        client.login(base, "robin", "pw")
        val day = client.calendar("2026-12-09", "2026-12-31", "following", "Europe/London").single()
        val q = seen.last().url
        assertEquals("Europe/London", q.queryParameter("timezone"))
        assertEquals("following", q.queryParameter("filter"))
        assertEquals("s1", day.items.single().target)
        assertEquals(listOf("season_premiere"), day.items.single().badges)
        val box = client.searchBoxSets("potter").single()
        assertEquals(8, box.movieCount)
        assertEquals("L1", client.boxSetById("1241", box.libraryId)!!.libraryId)
        assertEquals("L1", seen.last().url.queryParameter("library_id"))
        assertEquals("Jean-Luc Picard", client.searchPeople("luc").single().name)
        val also = client.itemCollections("m1")
        assertEquals("Oscar Winners", also.items.single().title)
        assertEquals("m2", also.previewItems.single().id)
        val mine = client.ownCollectionsFor("m1")
        assertEquals("m1", seen.last().url.queryParameter("contains_item"))
        assertEquals(listOf("u1"), mine.map { it.id }) // a synced list carries no contains and can't be edited
        client.setInCollection(mine.single(), "m1", true)
        assertEquals("PUT", seen.last().method)
        assertEquals("""{"position":4}""", seen.last().body!!.utf8())
        client.muteSeries("s1", true)
        assertEquals("PUT", seen.last().method)
        assertEquals(2, client.seedTaste(listOf("m1", "m2")))
        assertEquals("""{"item_ids":["m1","m2"]}""", seen.last().body!!.utf8())
        val sub = client.subtitleSync("f1", "stored-5")
        assertEquals("\"v3\"", sub.etag)
        assertEquals("no_match", sub.sync?.status)
        assertEquals(500, client.setSubtitleTiming("f1", "stored-5", 500, 1.0, sub.etag).timing.offsetMs)
        assertEquals("\"v3\"", seen.last().headers["If-Match"])
        assertEquals("""{"offset_ms":500,"scale":1.0}""", seen.last().body!!.utf8())
    }

    @Test
    fun speedTestRowGalleryAndSavedTitles() = runTest {
        client.login(base, "robin", "pw")
        val r = client.measureSpeed(300_000, 8_000)
        assertEquals("true", seen.last().url.queryParameter("media_path"))
        assertEquals("rcpt", r.receipt)
        assertTrue(r.kbps in 100..1_000_000)
        client.reportSpeed(speedResult(10_000_000, 2_000, "rcpt"), "ethernet", manual = true)
        val sent = seen.last().body!!.utf8()
        assertEquals("""{"kbps":40000,"bytes":10000000,"duration_ms":2000,"transport":"ethernet","manual":true,"connection_receipt":"rcpt"}""", sent)
        val recipes = client.rowRecipes()
        assertEquals(listOf("Hidden Gems"), recipes.map { it.name }) // admin-only recipes stay out
        val id = client.addHomeRow(recipes.single(), 5)
        val put = seen.last().body!!.utf8()
        assertTrue(put, "\"is_user_added\":true,\"user_section_type\":\"hidden_gems\",\"user_config\":{\"min_rating\":7},\"user_title\":\"Hidden Gems\"" in put)
        assertTrue(put, "\"listed_ids\":[\"$id\"]" in put)
        client.removeHomeRow(id)
        assertEquals("""{"overrides":[],"listed_ids":["$id"]}""", seen.last().body!!.utf8())
        assertTrue(client.watchlistTitlesOn())
        val heat = client.watchlistTitles().single()
        assertEquals(949L, heat.tmdbId)
        assertEquals("Heat", heat.asRequest().title)
        client.setWatchlistTitle("movie", 949, true)
        assertEquals("PUT", seen.last().method)
        assertEquals("/api/v2/watchlist/titles/movie/949", seen.last().url.encodedPath)
    }

    @Test
    fun requestCarriesTitle() = runTest {
        client.login(base, "robin", "pw")
        val found = client.searchRequests("heat")
        // Silo's search carries each title's request state, not a request: it must decode, and an active one reads as a request.
        assertNull(found[0].active)
        assertEquals("rq7", found[1].active?.id)
        assertEquals("Getting 40%", found[1].active?.cardText)
        val r = client.createRequest(found[0])
        assertEquals("rq1", r.id)
        val body = seen.last().body!!.utf8()
        assertTrue(body, "\"title\":\"Heat\"" in body) // Silo answers 422 without it
    }

    @Test
    fun seasonPicksAndFollow() = runTest {
        client.login(base, "robin", "pw")
        val d = client.requestDetail("series", 77)!!
        assertEquals(listOf(3), d.missing.map { it.number })
        assertEquals("Book Two", d.seasons[1].label)
        assertEquals("Season 3", d.seasons[2].label)
        assertEquals("rq9", d.request.requestId)
        assertFalse(d.request.requestedByViewer)
        assertTrue(client.followRequest("series", 77, true).following)
        assertEquals("PUT", seen.last().method)
        // Picked seasons go sorted; a film never sends any.
        client.createRequest(RequestMedia(77, "series", "Show"), listOf(3, 2))
        assertTrue(seen.last().body!!.utf8().endsWith(""""seasons":[2,3]}"""))
        client.createRequest(RequestMedia(949, "movie", "Heat"), listOf(1))
        assertFalse("seasons" in seen.last().body!!.utf8())
        assertNull(client.requestDetail("movie", 1)) // 404 from the server: no detail, no picks
    }

    @Test
    fun discoverRows() = runTest {
        client.login(base, "robin", "pw")
        val rows = client.requestDiscover()
        assertEquals(listOf("Trending Movies", "Danish Crime"), rows.map { it.title })
        assertEquals("Heat", rows[0].results[0].title)
        assertTrue(rows[0].results[1].onServer)
    }

    @Test
    fun seriesTrackPicksAreSaved() = runTest {
        client.login(base, "robin", "pw")
        client.saveAudioPref("s1", 1, AudioTrack(codec = "eac3", language = "ja", title = "Japanese 5.1", channels = 6, layout = "5.1"))
        assertEquals("PUT", seen.last().method)
        assertEquals("""{"audio_track_index":1,"audio_language":"ja","track_signature":{"language":"ja","title":"Japanese 5.1","codec":"eac3","layout":"5.1","channels":6}}""", seen.last().body!!.utf8())
        client.saveSubtitlePref("s1", SubtitleTrack("file:55:subtitle:2", 2, "subrip", "en", "English (SDH)", hearingImpaired = true, delivery = "embedded"))
        assertEquals("""{"subtitle_track_index":2,"subtitle_mode":"always","subtitle_language":"en","track_signature":{"source":"embedded","language":"en","codec":"subrip","label":"English (SDH)","forced":false,"hearing_impaired":true}}""", seen.last().body!!.utf8())
        client.saveSubtitlePref("s1", null)
        assertEquals("""{"subtitle_track_index":-1,"subtitle_mode":"off"}""", seen.last().body!!.utf8())
    }

    @Test
    fun alertSwitchesAndProblemReports() = runTest {
        client.login(base, "robin", "pw")
        assertEquals(NotificationPrefs(true, true), client.notificationPrefs())
        val after = client.setNotificationPrefs(nextUp = false)
        // Only the switch that changed goes: Silo keeps the others.
        assertEquals("""{"notify_next_up":false}""", seen.last().body!!.utf8())
        assertEquals(false, after?.notifyNextUp)

        val st = client.issueStatus()!!
        assertTrue(st.on)
        assertTrue(st.shared("metadata"))
        assertFalse(st.shared("audio"))
        assertEquals("Something else", IssueCategories.label("smell"))
        val r = client.reportIssue(NewIssue("sub-1", IssueTarget("episode", "e1"), "audio", "Out of sync with the picture", mediaFileId = "55", positionMs = 754_000, playbackSessionId = "S1"))
        assertEquals("r1", r.id)
        assertEquals("POST", seen.last().method)
        assertEquals("""{"submission_id":"sub-1","target":{"kind":"episode","content_id":"e1"},"category":"audio","description":"Out of sync with the picture","media_file_id":"55","position_ms":754000,"playback_session_id":"S1"}""", seen.last().body!!.utf8())
    }

    @Test
    fun yourReports() = runTest {
        client.login(base, "robin", "pw")
        val list = client.issueReports()
        assertEquals("/api/v2/issues", seen.last().url.encodedPath)
        assertEquals("Show · S2:E3 Thaw", list[0].titleText)
        assertEquals("Open", list[0].statusText)
        // A receipt keeps only status and category: the title is gone from this profile's view.
        assertEquals("A title no longer on the server", list[1].titleText)
        assertEquals("Closed", list[1].statusText)
        assertEquals("Something else", IssueCategories.label(list[1].category))
        val one = client.issueReport("r1")
        assertEquals("New copy tonight.", one.lastReply?.body)
        assertEquals("Alex", one.lastReply?.authorName)
        val fixed = client.issueAction("r1", "resolve")!!
        assertEquals("POST", seen.last().method)
        assertEquals("/api/v2/issues/r1/resolve", seen.last().url.encodedPath)
        assertEquals("Fixed", fixed.statusText)
        assertNull(client.issueAction("r1", "withdraw"))
        assertEquals("DELETE", seen.last().method)
    }

    @Test
    fun hiddenTitlesAndAllowances() = runTest {
        client.login(base, "robin", "pw")
        assertTrue(client.notInterestedOn())
        assertEquals("Hidden One", client.notInterestedTitles().items.single().title)
        assertTrue(client.allowancesOn())
        val rows = client.titleAllowances("m1")
        assertEquals("Above PG, age 10", rows[0].note)
        assertTrue(rows[0].canToggle)
        assertFalse(rows[1].canToggle)
        client.setTitleAllowed("2", "m1", true)
        assertEquals("PUT", seen.last().method)
        client.setTitleAllowed("2", "m1", false)
        assertEquals("DELETE", seen.last().method)
        assertEquals("/api/v2/profiles/2/allowed-titles/m1", seen.last().url.encodedPath)
    }

    @Test
    fun speedTextAndVerdict() {
        assertEquals("84 Mbps", speedText(84_400))
        assertEquals("950 kbps", speedText(950))
        assertTrue(speedVerdict(90_000).startsWith("Enough for 4K remuxes"))
        assertTrue(speedVerdict(12_000).startsWith("Enough for HD"))
        assertEquals(100, speedResult(10, 5_000).kbps) // Silo refuses readings under 100 kbps
    }

    @Test
    fun loginStoresSessionAndSendsDeviceHeaders() = runTest {
        client.login(base, "robin", "pw")
        assertEquals("AT1", store.accessToken)
        assertEquals("robin", store.account?.username)
        val r = seen.last()
        assertEquals("aurora-test", r.headers["X-Silo-Device-Id"])
        assertEquals("firetv", r.headers["X-Silo-Device-Platform"])
    }

    @Test
    fun temporaryPasswordIsRefusedAndSignedOut() = runTest {
        val e = runCatching { client.login(base, "gran", "temp") }.exceptionOrNull() as SiloException
        assertTrue(e.needsNewPassword)
        assertEquals(TEMPORARY_PASSWORD, e.message)
        assertNull(store.accessToken)
        assertNull(store.account)
        assertTrue(seen.any { it.url.encodedPath == "/api/v2/auth/logout" })
    }

    @Test
    fun wrongPasswordSurfacesServerDetail() = runTest {
        val e = runCatching { client.login(base, "robin", "nope") }.exceptionOrNull() as SiloException
        assertEquals(401, e.status)
        assertEquals("Wrong username or password.", e.message)
        assertNull(store.accessToken)
    }

    @Test
    fun deviceSignInAdoptsTokens() = runTest {
        val s = client.startDeviceLogin(base)
        assertEquals("48217730", s.userCode)
        val p = client.pollDeviceLogin(base, s.deviceCode)
        assertEquals("approved", p.status)
        assertEquals("AT1", store.accessToken)
    }

    @Test
    fun expiredTokenRefreshesOnceAndRetries() = runTest {
        client.login(base, "robin", "pw")
        accessValid = "AT-NEW" // server now rejects AT1; refresh hands out AT2
        val refreshCalls = { seen.count { it.url.encodedPath == "/api/v2/auth/refresh" } }
        val profiles = runCatching { client.profiles() }
        // AT2 is accepted after refresh, because the refresh handler sets it valid
        assertTrue(profiles.isSuccess)
        assertEquals(1, refreshCalls())
        assertEquals("AT2", store.accessToken)
        assertEquals("RT2", store.refreshToken)
    }

    @Test
    fun profileHeadersFollowTheChosenProfile() = runTest {
        client.login(base, "robin", "pw")
        val p = client.profiles().single()
        assertTrue(p.hasPin); assertTrue(p.autoSkipIntro)
        store.profile = p; store.profileToken = "PT"
        client.home()
        val r = seen.last()
        assertEquals("7", r.headers["X-Profile-Id"])
        assertEquals("PT", r.headers["X-Profile-Token"])
        assertTrue(r.url.query!!.contains("backdrop_width=1920"))
    }

    @Test
    fun homeParsesResumeRows() = runTest {
        client.login(base, "robin", "pw")
        val s = client.home().single()
        assertTrue(s.isResumeRow)
        val it = s.items.single()
        assertEquals(0.25f, it.progress!!, 0.001f)
        assertEquals("s1", it.detailTarget)
        assertEquals("S1:E1", it.episodeLabel)
    }

    @Test
    fun categoryQueriesSendAnAllGroupAndOneAnyGroupEach() = runTest {
        client.login(base, "robin", "pw")
        val m = app.aurora.silo.discover.MicroGenres.sections.flatMap { it.items }.first { it.title == "Comic book and superhero films" }
        client.query(CatalogQuery(type = "movie", rules = listOf(Rules.genre("Action")), anyOf = m.any))
        val body = kotlinx.serialization.json.Json.parseToJsonElement(seen.last { it.url.encodedPath == "/api/v2/catalog/query" }.body!!.utf8()).jsonObject
        val groups = body.getValue("groups").jsonArray.map { it.jsonObject }
        assertEquals(listOf("all", "any"), groups.map { it.getValue("match").jsonPrimitive.content })
        assertEquals("all", body.getValue("match").jsonPrimitive.content)
        assertTrue(groups[1].getValue("rules").jsonArray.size >= 3)
        assertTrue("skip_total" !in body)
    }

    @Test
    fun aKidsPageReadsPastARunOfTitlesThatDoNotFit() = runTest {
        client.login(base, "robin", "pw")
        fun t(id: String, rating: String?) = """{"content_id":"$id","type":"movie","title":"$id","genres":["Animation"]${rating?.let { ""","content_rating":"$it"""" }.orEmpty()}}"""
        queryPages = listOf(
            """{"items":[${t("r1", "R")},${t("r2", "R")},${t("r3", "18")}],"page":{"has_more":true,"next_cursor":"1"},"total":8}""",
            """{"items":[${t("m1", "TV-MA")},${t("m2", "15")}],"page":{"has_more":true,"next_cursor":"2"},"total":8}""",
            """{"items":[${t("a", "U")},${t("b", "15")},${t("c", null)}],"page":{"has_more":false},"total":8}""",
        )
        val before = seen.count { it.url.encodedPath == "/api/v2/catalog/query" }
        val page = client.query(CatalogQuery(type = "movie", limit = 24, kidsShelf = true))
        assertEquals("only what fits comes back", listOf("a", "c"), page.items.map { it.id })
        assertEquals("three pages were read to find them", 3, seen.count { it.url.encodedPath == "/api/v2/catalog/query" } - before)
        assertEquals("the list has ended", false, page.page?.hasMore)
        assertEquals("the count leaves out what was dropped", 2, page.total)

        // Any other question takes the first page as it is.
        assertEquals(listOf("r1", "r2", "r3"), client.query(CatalogQuery(type = "movie", limit = 24)).items.map { it.id })
        queryPages = null
    }

    /**
     * Seen on a Fire TV in Kids mode: "Silo refused this request (400). The cursor is malformed,
     * tampered with, or belongs to a different query." Silo signs a cursor over the page size, and
     * the last page of a joined answer asked for "what is still wanted", a smaller number.
     */
    @Test
    fun everyPageOfOneQuestionAsksForTheSameNumber() = runTest {
        client.login(base, "robin", "pw")
        signedTitles = 450
        fun limits(from: Int) = seen.drop(from).filter { it.url.encodedPath == "/api/v2/catalog/query" }
            .map { kotlinx.serialization.json.Json.parseToJsonElement(it.body!!.utf8()).jsonObject.getValue("limit").jsonPrimitive.content }

        var mark = seen.size
        val joined = client.query(CatalogQuery(type = "movie", limit = 250))
        assertEquals("three whole pages, not two and a half", listOf("100", "100", "100"), limits(mark))
        assertEquals(300, joined.items.size)
        assertEquals(300, joined.items.map { it.id }.toSet().size)

        // A Kids page loses titles after the server answers, so the count held is no multiple of the page size.
        mark = seen.size
        val kids = client.query(CatalogQuery(type = "movie", limit = 250, kidsShelf = true))
        assertTrue("every page asked for 100: " + limits(mark), limits(mark).all { it == "100" })
        assertTrue("enough came back", kids.items.size >= 250)
        assertTrue("nothing rated R", kids.items.none { it.contentRating == "R" })

        // The caller pages on from the cursor handed back with the question it asked before.
        val next = client.query(CatalogQuery(type = "movie", limit = 250, cursor = joined.page!!.nextCursor))
        assertEquals("q300", next.items.first().id)
        assertEquals(150, next.items.size)

        // A cursor from another question is refused, and the refusal says what it is.
        try { client.query(CatalogQuery(type = "series", limit = 24, cursor = joined.page!!.nextCursor)); org.junit.Assert.fail("a cursor crossed to another question") }
        catch (e: SiloException) { assertTrue(e.isStaleCursor) }
        signedTitles = null
    }

    /**
     * Seen on a Fire TV: "Can't play this title. ... can't reach your Silo server. Check your network."
     * The server was reached. Its watch page names a marker's ends "start_seconds" and "end_seconds",
     * the app read "start" and "end", and no title with an intro or credits marker could start.
     */
    @Test
    fun skipMarkersReadInBothOfSilosSpellings() = runTest {
        client.login(base, "robin", "pw")
        val w = client.watch("m1")
        val file = w.versions.single()
        assertEquals(10.0, file.intro!!.start, 0.0); assertEquals(70.0, file.intro!!.end, 0.0)
        assertEquals(5000.0, file.credits!!.start, 0.0); assertEquals(5400.0, file.credits!!.end, 0.0)
        // The watch page carries the chosen file's markers on the title too, in the same spelling.
        val top = SiloJson.decodeFromString(Item.serializer(), """{"content_id":"m1","type":"movie","title":"Film","credits":{"start_seconds":5000,"end_seconds":5400,"confidence":0.4},"versions":[]}""")
        assertEquals(5400.0, top.credits!!.end, 0.0)
        // A title's own page keeps the short names.
        val page = SiloJson.decodeFromString(Item.serializer(), """{"content_id":"m1","type":"movie","title":"Film","intro":{"start":10,"end":70},"versions":[{"file_id":"55","recap":{"start":0,"end":28},"preview":{"start_seconds":600,"end_seconds":630}}]}""")
        assertEquals(70.0, page.intro!!.end, 0.0)
        assertEquals(28.0, page.versions[0].recap!!.end, 0.0)
        assertEquals(600.0, page.versions[0].preview!!.start, 0.0)
        // Written back out, as the library kept on disk is, it reads the same again.
        assertEquals(page, SiloJson.decodeFromString(Item.serializer(), SiloJson.encodeToString(Item.serializer(), page)))
        // And Play gets as far as a stream.
        val started = PlaybackSession(client, client, TestDevice.profile, Profile("7", "Robin")).start(PlayRequest("m1"))
        assertEquals("S1", started.sessionId)
    }

    /** An answer the app cannot read names itself and the place, and never reads as a network fault. */
    @Test
    fun anUnreadableAnswerSaysWhichAndWhere() {
        assertEquals("watch/…", SiloException.plain("/watch/8f3a2c?image_size=large"))
        assertEquals("playback/start", SiloException.plain("/playback/start"))
        val e = runCatching { SiloJson.decodeFromString(Item.serializer(), """{"content_id":"m1","versions":[{"file_id":"55","intro":{"from":1}}]}""") }.exceptionOrNull()!!
        assertEquals("versions[0].intro", SiloException.where(e))
        val x = SiloException(200, "watch/…, at versions[0].intro", SiloException.UNREADABLE)
        assertTrue(x.isUnreadable); assertFalse(x.isOffline); assertFalse(x.isCutShort)
    }

    @Test
    fun aQueryCanSkipTheExactCountAndAsksInPagesOf100() = runTest {
        client.login(base, "robin", "pw")
        client.query(CatalogQuery(type = "series", sort = "last_air_date", limit = 200, skipTotal = true))
        val bodies = seen.filter { it.url.encodedPath == "/api/v2/catalog/query" }.map { kotlinx.serialization.json.Json.parseToJsonElement(it.body!!.utf8()).jsonObject }
        // The mock server says has_more false, so one page of Silo's largest size.
        assertEquals(1, bodies.size)
        assertEquals("100", bodies[0].getValue("limit").jsonPrimitive.content)
        assertEquals("true", bodies[0].getValue("skip_total").jsonPrimitive.content)
        assertEquals("last_air_date", bodies[0].getValue("sort").jsonPrimitive.content)
    }

    @Test
    fun aTitleSeenBeforeStillResumes() {
        // Silo keeps "completed" on a progress row for good and its own resume skips such rows, so a title
        // being watched again would start over. The app names the saved place. On the Cube, 0.37.4 left
        // this to Silo and two ticked episodes started at 0:00.
        assertEquals(240.0, startFor(PlayRequest("e1"), played = true, resumeSeconds = 240.0))
        // A finished title holds position 0: it starts over, by Silo's rule.
        assertEquals(null, startFor(PlayRequest("e1"), played = true, resumeSeconds = 0.0))
        // A first watch is Silo's to resume.
        assertEquals(null, startFor(PlayRequest("e1"), played = false, resumeSeconds = 240.0))
        // A place the viewer named wins, and Start over is a named 0.
        assertEquals(0.0, startFor(PlayRequest("e1", startAt = 0.0), played = true, resumeSeconds = 240.0))
        // Incognito names its own start: the saved place, or the beginning.
        assertEquals(240.0, startFor(PlayRequest("e1", incognito = true), played = false, resumeSeconds = 240.0))
        assertEquals(240.0, startFor(PlayRequest("e1", incognito = true), played = true, resumeSeconds = 240.0))
        assertEquals(0.0, startFor(PlayRequest("e1", incognito = true), played = true, resumeSeconds = 0.0))
    }

    /**
     * 15 December 2026, Fire TV Cube, 0.42.0: a film with a 4K file and a 1080p file played the 1080p one whichever
     * row of the Version list was ticked. Silo swaps in another version when it will not play the one asked for,
     * and says so only in a field of its plan. A file picked by hand is now asked for as that file and no other.
     * When Silo refuses, the app asks again with the choice left open, and keeps the refusal's words.
     */
    /** "Default version" on this Fire TV decides the file asked for when none was picked, and a pick by hand wins over it. */
    @Test
    fun theFireTvsDefaultVersionDecidesTheFileAskedFor() = runTest {
        client.login(base, "robin", "pw")
        val profile = Profile("7", "Robin")
        fun asked() = seen.last { it.url.encodedPath == "/api/v2/playback/start" }.let { kotlinx.serialization.json.Json.parseToJsonElement(it.body!!.utf8()).jsonObject }
        PlaybackSession(client, client, TestDevice.profile, profile).start(PlayRequest("m2"))
        assertEquals("best: the 4K file", "71", asked().getValue("file_id").jsonPrimitive.content)
        PlaybackSession(client, client, TestDevice.profile, profile, app.aurora.silo.lounge.VersionPick.HD).start(PlayRequest("m2"))
        assertEquals("72", asked().getValue("file_id").jsonPrimitive.content)
        assertFalse("a default is no pick by hand: Silo stays free to choose", "allow_alternate_versions" in asked())
        assertFalse("and no quality limit goes to the server for it", asked()["quality_preference"]?.jsonPrimitive?.content == "1080p")
        PlaybackSession(client, client, TestDevice.profile, profile, app.aurora.silo.lounge.VersionPick.HD).start(PlayRequest("m2", fileId = "71"))
        assertEquals("a pick by hand wins", "71", asked().getValue("file_id").jsonPrimitive.content)
        assertEquals("false", asked().getValue("allow_alternate_versions").jsonPrimitive.content)
    }

    @Test
    fun aFilePickedByHandIsAskedForAsThatFileAndTheRefusalIsKept() = runTest {
        client.login(base, "robin", "pw")
        val profile = Profile("7", "Robin")
        fun starts() = seen.filter { it.url.encodedPath == "/api/v2/playback/start" }.map { kotlinx.serialization.json.Json.parseToJsonElement(it.body!!.utf8()).jsonObject }
        keepFileRefusal = """{"reason":"transcoding_disabled","message":"Transcoding is disabled for this source.","retryable":false}"""

        val st = PlaybackSession(client, client, TestDevice.profile, profile).start(PlayRequest("m2", fileId = "71"))
        val asked = starts()
        assertEquals("one ask for the file alone, one with the choice left open", 2, asked.size)
        assertEquals("false", asked[0].getValue("allow_alternate_versions").jsonPrimitive.content)
        assertFalse("the second ask leaves the field out", "allow_alternate_versions" in asked[1])
        assertEquals("71", asked[0].getValue("file_id").jsonPrimitive.content); assertEquals("71", asked[1].getValue("file_id").jsonPrimitive.content)
        assertTrue("each ask is a new attempt", asked[0].getValue("playback_attempt_id") != asked[1].getValue("playback_attempt_id"))
        assertEquals("the version asked for", "71", st.version.fileId)
        assertEquals("the file which plays", "72", st.playing.fileId)
        assertTrue(st.swapped)
        assertTrue("the reason is kept in words a viewer reads", st.pickRefused!!.contains("converting is turned off"))
        assertEquals("the sound as it reaches the device", 6, st.plan.effectiveRecipe?.audioChannels)

        // Nothing picked: one ask, and Silo is free to choose. The swap still shows in what plays.
        seen.clear()
        val auto = PlaybackSession(client, client, TestDevice.profile, profile).start(PlayRequest("m2"))
        assertEquals(1, starts().size)
        assertFalse("allow_alternate_versions" in starts()[0])
        assertTrue(auto.swapped); assertEquals(null, auto.pickRefused)

        // A title with one file has nothing to swap: the field stays out even when the file is named.
        keepFileRefusal = null; seen.clear()
        val one = PlaybackSession(client, client, TestDevice.profile, profile).start(PlayRequest("m1", fileId = "55"))
        assertEquals(1, starts().size); assertFalse("allow_alternate_versions" in starts()[0])
        assertFalse(one.swapped)

        // The account's limit refuses every file alike: no second ask, and the refusal stands.
        keepFileRefusal = """{"reason":"stream_limit_reached","message":"Limit.","retryable":true}"""; seen.clear()
        val refused = runCatching { PlaybackSession(client, client, TestDevice.profile, profile).start(PlayRequest("m2", fileId = "71")) }.exceptionOrNull() as PlaybackUnavailable
        assertEquals(1, starts().size); assertEquals("stream_limit_reached", refused.reason)
        keepFileRefusal = null
    }

    /**
     * On the Cube, quick jumps ended in "Your account is already playing as many videos at once as it's
     * allowed to", and two first starts in "Failed to resolve remux seek position." Silo marks both as
     * worth a second try. The app now keeps that mark and Silo's reason, and words the second for a viewer.
     */
    @Test
    fun aRefusedStartKeepsSilosReasonAndWhetherASecondTryCouldPass() = runTest {
        client.login(base, "robin", "pw")
        val profile = Profile("7", "Robin")
        val limit = "Your account is already playing as many videos at once as it's allowed to. Stop anything else playing or paused on your account, then try again."
        startRefusal = """{"reason":"stream_limit_reached","message":"$limit","retryable":true}"""
        val a = runCatching { PlaybackSession(client, client, TestDevice.profile, profile).start(PlayRequest("m1", startAt = 900.0)) }.exceptionOrNull() as PlaybackUnavailable
        assertEquals("stream_limit_reached", a.reason); assertTrue(a.retryable)
        assertEquals("Silo's own words on an account limit stand", limit, a.message)

        startRefusal = """{"reason":"transcode_start_failed","message":"Failed to resolve remux seek position.","retryable":true}"""
        val b = runCatching { PlaybackSession(client, client, TestDevice.profile, profile).start(PlayRequest("m1", startAt = 900.0)) }.exceptionOrNull() as PlaybackUnavailable
        assertTrue(b.retryable)
        assertFalse("no server step is named to a viewer", b.message!!.contains("remux"))
        assertTrue(b.message!!.contains("Try again"))

        startRefusal = """{"reason":"policy_denied","message":"Playback is denied by server policy."}"""
        val c = runCatching { PlaybackSession(client, client, TestDevice.profile, profile).start(PlayRequest("m1")) }.exceptionOrNull() as PlaybackUnavailable
        assertFalse("a refusal by policy is not tried again", c.retryable)
        assertEquals("Playback is denied by server policy.", c.message)
        startRefusal = null
        assertEquals("with no reason and no words the app still says something", "Silo found no way to play this file on this device.", StartRefusal.say(null, " "))
        // Each try is a new attempt to Silo, which refuses an attempt id it has seen.
        val ids = seen.filter { it.url.encodedPath == "/api/v2/playback/start" }.map { kotlinx.serialization.json.Json.parseToJsonElement(it.body!!.utf8()).jsonObject.getValue("playback_attempt_id").jsonPrimitive.content }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun playbackStartsReportsAndStopsInSequence() = runTest {
        client.login(base, "robin", "pw")
        val profile = Profile("7", "Robin", qualityPreference = "original")
        val session = PlaybackSession(client, client, TestDevice.profile, profile)
        val started = session.start(PlayRequest("m1"))
        assertEquals("S1", started.sessionId)
        assertTrue(started.url == "$base/api/v2/playback/transcode/S1/master.m3u8?st=x")
        val startBody = seen.first { it.url.encodedPath == "/api/v2/playback/start" }.body!!.utf8()
        assertTrue(startBody.contains("\"file_id\":\"55\""))
        assertTrue(startBody.contains("\"quality_preference\":\"auto\""))
        assertTrue(startBody.contains("\"video_evidence\":\"exact\""))
        assertFalse("resume is left to the server", startBody.contains("start_position"))

        // "Subtitles off" (-1 inside the app) is sent as no index: Silo refuses negative ones.
        PlaybackSession(client, client, TestDevice.profile, profile).start(PlayRequest("m1", subtitleTrackIndex = -1, audioTrackIndex = -1))
        val offBody = seen.last { it.url.encodedPath == "/api/v2/playback/start" }.body!!.utf8()
        assertFalse(offBody.contains("subtitle_track_index"))
        assertFalse(offBody.contains("audio_track_index"))

        // a transcode that starts at 300 s reports source time
        assertEquals(310.0, session.sourceSeconds(10.0), 0.0)
        assertTrue(session.needsRestartFor(2500.0))
        assertFalse(session.needsRestartFor(400.0))

        session.report(10.0, paused = false)
        session.report(20.0, paused = true)
        session.stop(25.0, paused = true)
        session.stop(25.0, paused = true) // second stop is ignored
        val sent = seen.filter { it.url.encodedPath.startsWith("/api/v2/playback/S1") }.map { it.method + " " + it.body!!.utf8() }
        assertEquals(3, sent.size)
        assertTrue(sent[0].contains("\"sequence\":1") && sent[0].contains("\"position\":310.0"))
        assertTrue(sent[2].startsWith("DELETE") && sent[2].contains("\"sequence\":3") && sent[2].contains("stop_id"))
    }

    @Test
    fun failedPlanAsksSiloForAnotherRoute() = runTest {
        client.login(base, "robin", "pw")
        val session = PlaybackSession(client, client, TestDevice.profile, Profile("7", "Robin"))
        session.start(PlayRequest("m1"))
        assertTrue(session.canRecover)
        val next = session.recover(300.0, "decoder_error", "This Fire TV can't decode this file.")!!
        assertEquals("plan-0002", next.plan.planId)
        assertTrue(next.url.contains("st=y"))
        val event = seen.first { it.url.encodedPath == "/api/v2/playback/route-events" }.body!!.utf8()
        assertTrue(event, "\"event\":\"plan_failed\"" in event && "\"failure_classification\":\"decoder_error\"" in event)
        val body = seen.last { it.url.encodedPath == "/api/v2/playback/S1/replan" }.body!!.utf8()
        assertTrue(body, "\"operation\":\"failure_recovery\"" in body)
        assertTrue(body, "\"failed_plan_id\":\"plan-0001\"" in body)
        assertTrue(body, "\"attempted_plan_keys\":[\"v3:key-one\"]" in body)
        assertTrue(body, "\"attempt_count\":2" in body)
        assertTrue(body, "\"position_seconds\":600.0" in body) // the start plan began 300 s in
        assertTrue(body, "\"selected_tracks\":{\"audio\":{\"id\":\"file:55:audio:0\",\"index\":0}}" in body)
        assertTrue(body, "\"failure\":{\"classification\":\"decoder_error\"" in body)
        // The second failure sends both keys, so Silo never hands back a route already tried.
        session.recover(10.0, "decoder_error", null)
        val again = seen.last { it.url.encodedPath == "/api/v2/playback/S1/replan" }.body!!.utf8()
        assertTrue(again, "\"attempted_plan_keys\":[\"v3:key-one\",\"v3:key-two\"]" in again)
    }

    /** The app's own sound decoder gave up on a film: Silo plans the next route for a device without it. */
    @Test
    fun aFailedOwnSoundDecoderIsLeftOutOfTheNextPlan() = runTest {
        client.login(base, "robin", "pw")
        val own = listOf("truehd", "dts")
        val p = TestDevice.profile
        val device = p.copy(
            capabilities = p.capabilities.copy(codecsAudio = p.capabilities.codecsAudio + own),
            context = p.context.copy(deliveries = p.context.deliveries.mapValues { (name, d) -> d.copy(audioDecodeCodecs = app.aurora.silo.lounge.OwnSound.decodes(d.audioDecodeCodecs, own, name)) }),
            ownSound = own,
        )
        val session = PlaybackSession(client, client, device, Profile("7", "Robin"))
        session.start(PlayRequest("m1"))
        val start = seen.last { it.url.encodedPath == "/api/v2/playback/start" }.body!!.utf8()
        assertTrue(start, "\"codecs_audio\":[\"aac\",\"ac3\",\"eac3\",\"truehd\",\"dts\"]" in start)
        assertEquals("on the file and its copy, not on segments", 2, Regex("\"audio_decode_codecs\":\\[\"aac\",\"ac3\",\"eac3\",\"truehd\",\"dts\"]").findAll(start).count())
        session.recover(300.0, "decoder_error", "This Fire TV can't decode this file.", ownSoundFailed = true)!!
        val body = seen.last { it.url.encodedPath == "/api/v2/playback/S1/replan" }.body!!.utf8()
        assertTrue(body, "truehd" !in body && "\"dts\"" !in body)
        assertTrue(body, "\"codecs_audio\":[\"aac\",\"ac3\",\"eac3\"]" in body)
        assertTrue("for the rest of this film", session.device.ownSound.isEmpty())
    }

    // The side-by-side run against Silo's own app: a set which passes Dolby Digital got a server-made stream for a
    // film whose file holds a Dolby Digital 5.1 track beside the TrueHD one.
    @Test
    fun aDolbyTrackInTheFileIsAskedForInPlaceOfAConvertedStream() = runTest {
        client.login(base, "robin", "pw")
        surroundFirst = true
        val p = TestDevice.profile
        val pass = listOf("ac3", "eac3")
        val device = p.copy(
            capabilities = p.capabilities.copy(audioPassthrough = AudioPassthrough(passthroughCodecs = pass, spatializerEnabled = false, maxChannels = 6, entries = emptyList())),
            context = p.context.copy(deliveries = p.context.deliveries.mapValues { (_, d) -> d.copy(audioPassthroughCodecs = pass) }),
            ownSound = listOf("truehd"), pcmChannels = 8,
        )
        val said = mutableListOf<String>()
        val session = PlaybackSession(client, client, device, Profile("7", "Robin")).also { it.say = said::add }
        val st = session.start(PlayRequest("m2", fileId = "72"))
        assertEquals("original_http", st.plan.delivery)
        assertEquals(1, st.plan.selectedTracks?.audio?.index)
        val starts = seen.filter { it.url.encodedPath == "/api/v2/playback/start" }.map { it.body!!.utf8() }
        assertEquals(2, starts.size)
        assertTrue(starts[1], "\"audio_track_index\":1" in starts[1] && "\"file_id\":\"72\"" in starts[1] && "\"allow_alternate_versions\":false" in starts[1])
        assertTrue("the stream opened first is closed", seen.any { it.method == "DELETE" && it.url.encodedPath.endsWith("/playback/S0") })
        assertTrue(said.toString(), said.any { it.startsWith("sound: asked again for track 2") })
        assertTrue(said.toString(), said.any { it.startsWith("start steps:") && it.endsWith("2 asks") })
    }

    @Test
    fun aTrackPickedByHandIsNotAskedForTwice() = runTest {
        client.login(base, "robin", "pw")
        surroundFirst = true
        val session = PlaybackSession(client, client, TestDevice.profile, Profile("7", "Robin"))
        session.start(PlayRequest("m2", fileId = "72", audioTrackIndex = 0))
        assertEquals(1, seen.count { it.url.encodedPath == "/api/v2/playback/start" })
    }

    @Test
    fun bufferingLowersQualityAndRestoreClearsTheLimit() = runTest {
        client.login(base, "robin", "pw")
        val session = PlaybackSession(client, client, TestDevice.profile, Profile("7", "Robin"))
        session.start(PlayRequest("m1"))
        val start = seen.last { it.url.encodedPath == "/api/v2/playback/start" }.body!!.utf8()
        assertTrue(start, "buffering_quality_v1" in start)
        assertEquals(listOf("1080p", "720p"), session.started.plan.qualities.map { it.name })

        // The link measured 9 Mbps against a 22 Mbps stream: evidence, so Silo learns it.
        val r = session.lower(100.0, observedKbps = 9000)
        assertTrue(r is QualityChange.Lowered)
        val body = seen.last { it.url.encodedPath == "/api/v2/playback/S1/replan" }.body!!.utf8()
        assertTrue(body, "\"operation\":\"quality_change\"" in body)
        assertTrue(body, "\"quality_preference\":\"auto\"" in body)
        assertTrue(body, "\"bandwidth_estimate_kbps\":15484" in body)
        assertTrue(body, "\"bandwidth_estimate_source\":\"observed_rebuffer\"" in body)
        assertTrue(body, "\"observed_throughput_kbps\":9000" in body)
        assertTrue(body, "\"failure\"" !in body)

        // A later failure recovery repeats the kept estimate, without a source.
        session.recover(10.0, "decoder_error", null)
        val rec = seen.last { it.url.encodedPath == "/api/v2/playback/S1/replan" }.body!!.utf8()
        assertTrue(rec, "\"bandwidth_estimate_kbps\":15484" in rec && "bandwidth_estimate_source" !in rec)

        // Restore quality: Auto with no estimate, and Silo drops the learned limit.
        assertTrue(session.restore(10.0) is QualityChange.Changed)
        val back = seen.last { it.url.encodedPath == "/api/v2/playback/S1/replan" }.body!!.utf8()
        assertTrue(back, "\"learned_limit\":\"clear\"" in back && "bandwidth_estimate_kbps" !in back)

        // A pick from the menu is for this playback; lowering leaves it alone.
        assertTrue(session.pick(10.0, "720p") is QualityChange.Changed)
        assertTrue(seen.last { it.url.encodedPath == "/api/v2/playback/S1/replan" }.body!!.utf8().contains("\"quality_preference\":\"720p\""))
        assertEquals(QualityChange.Refused, session.lower(10.0, 500))
    }

    @Test
    fun lowerWithoutEvidenceTeachesNothing() = runTest {
        client.login(base, "robin", "pw")
        val session = PlaybackSession(client, client, TestDevice.profile, Profile("7", "Robin"))
        session.start(PlayRequest("m1"))
        // A plan that received its media faster than its bitrate: the server is the slow part.
        session.lower(100.0, observedKbps = 40_000)
        val body = seen.last { it.url.encodedPath == "/api/v2/playback/S1/replan" }.body!!.utf8()
        assertTrue(body, "\"bandwidth_estimate_kbps\":15484" in body && "bandwidth_estimate_source" !in body && "observed_throughput_kbps" !in body)
    }

    @Test
    fun expiredSessionsAreReportedSoThePlayerCanReopen() = runTest {
        client.login(base, "robin", "pw")
        val session = PlaybackSession(client, client, TestDevice.profile, Profile("7", "Robin"))
        assertEquals(ReportOutcome.Skipped, session.report(1.0, paused = false)) // not started yet
        session.start(PlayRequest("m1"))
        assertEquals(ReportOutcome.Sent, session.report(1.0, paused = true))
        progressAnswer = 404
        assertEquals(ReportOutcome.Expired, session.report(3.0, paused = true))
        progressAnswer = 503
        assertEquals(ReportOutcome.Failed, session.report(4.0, paused = false))
        // 410: an admin or the paused timeout ended it. Leave, never reopen, and send nothing more.
        progressAnswer = 410
        assertEquals(ReportOutcome.Ended, session.report(5.0, paused = true))
        assertEquals(ReportOutcome.Skipped, session.report(6.0, paused = false))
    }

    @Test
    fun markWatchedSendsNoBody() = runTest {
        client.login(base, "robin", "pw")
        client.setWatched("m1", true)
        val r = seen.last()
        assertEquals("POST", r.method)
        assertEquals(0L, r.bodySize)
    }

    @Test
    fun aPlaceIsWrittenAsGivenAndARefusalIsNamed() = runTest {
        client.login(base, "robin", "pw")
        assertEquals(listOf("gone"), client.putProgress(listOf(ResumePlace("m1", 2410.5, 7000.0), ResumePlace("gone", 60.0, 1800.0))))
        val r = seen.last()
        assertEquals("POST", r.method)
        assertEquals("/api/v2/sync/progress", r.url.encodedPath)
        // No time of its own, and written over what stands there: the server then never keeps the older place.
        assertEquals("""{"items":[{"media_item_id":"m1","position_ms":2410500,"duration_ms":7000000,"force_overwrite":true},{"media_item_id":"gone","position_ms":60000,"duration_ms":1800000,"force_overwrite":true}]}""", r.body!!.utf8())
    }

    @Test
    fun trickplayLocatesTiles() {
        val t = Trickplay(10_000, 320, 180, 10, 10, 250, listOf(TrickplaySheet(0, "a"), TrickplaySheet(1, "b"), TrickplaySheet(2, "c")))
        val (sheet, col, row) = t.locate(1_234_000)!!
        assertEquals("b", sheet.url) // thumbnail 123 is on sheet 1
        assertEquals(3, col); assertEquals(2, row)
        assertNotNull(t.locate(99_999_999)) // clamps past the end
    }

    @Test
    fun demoCatalogHasAFullHome() = runTest {
        val d = DemoCatalog(0)
        val home = d.home()
        assertTrue(home.size >= 6)
        assertTrue(home.first().isResumeRow)
        val s = d.item("s0")
        assertEquals("s0e3x4", s.playContentId)
        d.setWatched("s0e3x4", true)
        assertEquals("s0e3x5", d.item("s0").playContentId)
    }

    @Test
    fun demoQueryFiltersSortsAndDismisses() = runTest {
        val d = DemoCatalog(0)
        val drama = d.query(CatalogQuery(type = "movie", rules = listOf(Rules.genre("Drama"), Rules.imdbAtLeast(7.5)), sort = "rating_imdb"))
        assertTrue(drama.items.isNotEmpty())
        assertTrue(drama.items.all { "Drama" in it.genres && (it.ratingImdb ?: 0.0) >= 7.5 })
        assertEquals(drama.items.maxOf { it.ratingImdb!! }, drama.items.first().ratingImdb)
        val unseen = d.query(CatalogQuery(rules = listOf(Rules.watched(false))))
        assertTrue(unseen.items.none { it.played })
        val cw = d.home().first { it.isResumeRow }
        d.dismiss("continue_watching", cw.items.first())
        assertTrue(d.home().first { it.isResumeRow }.items.none { it.id == cw.items.first().id })
        assertEquals(3, d.boxSet("m16")!!.items.size)
        assertTrue(d.query(CatalogQuery(personId = "p5")).items.isNotEmpty())
        val m = d.item("m0")
        assertEquals("8.1", m.rating("imdb")!!.display)
        assertEquals("84", m.rating("metacritic")!!.display)
    }

    @Test
    fun cardRatingsFallBackToCardFields() {
        val i = Item("x", ratingImdb = 7.25, ratingRtCritic = 91)
        assertEquals(listOf("imdb", "rt_critic"), i.allRatings.map { it.source })
        assertEquals("7.3", i.rating("imdb")!!.display)
    }
    @Test
    fun homeRowsRequestsAndSubtitleStyle() = runTest {
        client.login(base, "robin", "pw")
        val rows = client.homeRowSettings()
        assertEquals(listOf("s-continue", "u-gems"), rows.map { it.id })
        assertEquals("Keep watching", rows.first().label)
        client.saveHomeRows(rows.reversed().map { if (it.id == "s-continue") it.copy(hidden = false) else it })
        val put = seen.last { it.method == "PUT" }.body!!.utf8()
        assertTrue(put, "\"listed_ids\":[\"u-gems\",\"s-continue\"]" in put)
        assertTrue(put, "\"id\":\"o-1\",\"section_id\":\"s-continue\",\"position\":1,\"hidden\":false" in put)
        val heat = client.searchRequests("heat").first()
        assertEquals("https://image.tmdb.org/t/p/w342/p.jpg", heat.posterUrl)
        assertFalse(heat.onServer)
        assertEquals("xxlarge", client.subtitleStyle().fontSize)
        assertEquals("box", client.subtitleStyle().backgroundStyle)
    }

    @Test
    fun demoExtras() = runTest {
        val d = DemoCatalog(0)
        val rows = d.homeRowSettings()
        d.saveHomeRows(rows.map { if (it.id == "cw") it.copy(hidden = true) else it }.let { listOf(it.last()) + it.dropLast(1) })
        val home = d.home()
        assertTrue(home.none { it.id == "cw" })
        assertEquals("fl", home.first().id)
        assertTrue(d.watch("m0").versions.first().chapters.size >= 6)
        val salt = d.searchRequests("salt").first()
        assertEquals("Downloading 43%", salt.request!!.statusText)
        d.createRequest(d.searchRequests("paper").first { !it.onServer })
        assertEquals("Waiting for approval", d.myRequests().first().statusText)
        assertEquals("Getting 43%", salt.request!!.cardText)
        assertEquals("Requested", d.myRequests().first().cardText)
    }

    @Test
    fun serverDownDuringRefreshKeepsTheSession() = runTest {
        client.login(base, "robin", "pw")
        accessValid = "AT-new"; refreshAnswer = 503
        var signedOut = false
        client.onSignedOut = { signedOut = true }
        val e = runCatching { client.profiles() }.exceptionOrNull() as SiloException
        assertTrue(e.isOffline)
        assertEquals("AT1", store.accessToken)
        assertEquals("RT1", store.refreshToken)
        assertFalse(signedOut)
    }

    @Test
    fun revokedRefreshEndsTheSessionOnce() = runTest {
        client.login(base, "robin", "pw")
        accessValid = "AT-new"; refreshAnswer = 401
        var signedOut = 0
        client.onSignedOut = { signedOut++ }
        val e = runCatching { client.profiles() }.exceptionOrNull() as SiloException
        assertTrue(e.isAuth)
        assertNull(store.accessToken)
        assertNull(store.refreshToken)
        assertEquals(1, signedOut)
    }

    @Test
    fun plainHttpOutsideHomeIsRefused() = runTest {
        val e = runCatching { client.login("http://silo.example.com", "robin", "pw") }.exceptionOrNull() as SiloException
        assertTrue(e.isInsecure)
        assertNull(store.accessToken)
    }

    @Test
    fun privateHostsAreRecognised() {
        for (h in listOf("localhost", "nas", "192.168.1.20", "10.0.0.5", "172.20.1.1", "100.101.102.103", "silo.local", "box.lan", "media.home.arpa", "tv.tailnet.ts.net", "[fd12::1]", "::1"))
            assertTrue(h, isPrivateHost(h))
        for (h in listOf("silo.example.com", "8.8.8.8", "172.32.0.1", "100.128.0.1", "2001:db8::1"))
            assertFalse(h, isPrivateHost(h))
    }

    /** The password is asked of the server under another device name; the session here goes on, and the one it brought is ended. */
    @Test fun aPasswordIsCheckedWithoutEndingTheSession() = runTest {
        client.login(base, "robin", "pw")
        val before = listOf(store.accessToken, store.refreshToken, store.account?.id); seen.clear()
        assertTrue(client.checkPassword("pw"))
        assertEquals(before, listOf(store.accessToken, store.refreshToken, store.account?.id))
        assertEquals(listOf("/api/v2/auth/login", "/api/v2/auth/logout"), seen.map { it.url.encodedPath })
        assertTrue("a device name of its own", seen.all { it.headers["X-Silo-Device-Id"] == store.deviceId + "-check" })
        seen.clear()
        assertFalse(client.checkPassword("wrong")); assertEquals(1, seen.size)
        assertFalse("the right password of another account", client.checkPassword("temp", "gran"))
        assertEquals(before, listOf(store.accessToken, store.refreshToken, store.account?.id))
    }
}

object TestDevice {
    private val hdr = HdrDetails(hdr10 = true, dolbyVisionProfiles = listOf(5, 8))
    private val subs = SubtitleCapabilities()
    private fun d(containers: List<String>) = DeliveryCapability(
        containers = containers, videoCodecs = listOf("h264", "hevc"), audioDecodeCodecs = listOf("aac", "ac3", "eac3"),
        audioPassthroughCodecs = listOf("ac3", "eac3"), hdrDetails = hdr, subtitles = subs,
    )
    val profile = DeviceProfile(
        ClientCapabilities("exact", "exact", listOf("h264", "hevc"), listOf("h264", "hevc"), listOf("aac", "ac3", "eac3"),
            listOf("mp4", "mkv"), "2160p", true, hdr),
        PlaybackContext(appVersion = "test", device = DeviceContext("firetv", model = "AFTKA"), output = OutputContext(hdr),
            deliveries = mapOf("original_http" to d(listOf("mp4", "mkv")), "progressive" to d(listOf("mp4")), "hls" to d(listOf("hls")))),
    )
}
