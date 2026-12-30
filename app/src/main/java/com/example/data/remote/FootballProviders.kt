package com.example.data.remote

import android.util.Log
import com.example.domain.LeagueInfo
import com.example.domain.MatchItem
import com.example.domain.MatchLiveStatRow
import com.example.domain.MatchStatus
import com.example.domain.StandingEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private const val TAG = "FootballProviders"

// ---- Provider Abstraction ----
interface FootballDataProvider {
    val providerName: String
    suspend fun fetchLeagueMatches(league: LeagueInfo): List<MatchItem>
    suspend fun fetchTeamRecentMatches(teamId: String, league: LeagueInfo): List<MatchItem>
    suspend fun fetchLeagueStandings(league: LeagueInfo): List<StandingEntry>
    suspend fun fetchEventStats(matchId: String, league: LeagueInfo): List<MatchLiveStatRow>
}

object NetworkClient {
    val okHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) PitchIQ/1.0"
                )
                .header("Accept", "application/json")
                .build()
            chain.proceed(req)
        }
        .build()

    suspend fun getString(url: String): String = withContext(Dispatchers.IO) {
        withRetry {
            val request = Request.Builder().url(url).get().build()
            okHttp.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code} for $url")
                }
                body
            }
        }
    }
}

suspend fun <T> withRetry(times: Int = 2, initialDelayMs: Long = 450L, block: suspend () -> T): T {
    var currentDelay = initialDelayMs
    var lastError: Throwable? = null
    repeat(times) { attempt ->
        try {
            return block()
        } catch (e: IOException) {
            lastError = e
            val msg = e.message.orEmpty()
            // Don't retry client 4xx except 429
            if (msg.contains("HTTP 404") || msg.contains("HTTP 400") || msg.contains("HTTP 401") || msg.contains("HTTP 403")) {
                throw e
            }
            if (attempt < times - 1) {
                delay(currentDelay)
                currentDelay *= 2
            }
        } catch (e: Exception) {
            throw e
        }
    }
    throw lastError ?: IOException("Network request failed after $times attempts")
}

// ---- ESPN Free Keyless Public Soccer Provider (Primary) ----
class EspnSoccerProvider : FootballDataProvider {
    override val providerName: String = "ESPN"

    private val baseSite = "https://site.api.espn.com/apis/site/v2/sports/soccer"
    private val baseStandings = "https://site.api.espn.com/apis/v2/sports/soccer"

    private fun dateRangeParam(): String {
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.add(Calendar.DAY_OF_YEAR, -10)
        val start = fmt.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, 31) // -10 to +21 days
        val end = fmt.format(cal.time)
        return "$start-$end"
    }

    private fun candidateSlugs(league: LeagueInfo): List<String> {
        val primary = league.espnSlug ?: return emptyList()
        return if (primary == "uefa.europa.conf") {
            listOf("uefa.europa.conf", "uefa.conf")
        } else {
            listOf(primary)
        }
    }

    override suspend fun fetchLeagueMatches(league: LeagueInfo): List<MatchItem> {
        val slugs = candidateSlugs(league)
        if (slugs.isEmpty()) return emptyList()
        val dates = dateRangeParam()
        var lastError: Throwable? = null

        for (slug in slugs) {
            // 1. Try 31-day rolling window around today for live + recent + upcoming fixtures
            val rangeUrl = "$baseSite/$slug/scoreboard?dates=$dates&limit=100"
            val rangeMatches = runCatching {
                val body = NetworkClient.getString(rangeUrl)
                parseScoreboardEvents(body, league, slug)
            }.onFailure {
                lastError = it
                Log.w(TAG, "ESPN range scoreboard failed for $slug: ${it.message}")
            }.getOrDefault(emptyList())

            if (rangeMatches.isNotEmpty()) {
                return rangeMatches
            }

            // 2. Fallback to default scoreboard (ESPN automatically selects the nearest matchday)
            val defaultUrl = "$baseSite/$slug/scoreboard?limit=100"
            val defaultMatches = runCatching {
                val body = NetworkClient.getString(defaultUrl)
                parseScoreboardEvents(body, league, slug)
            }.onFailure {
                lastError = it
                Log.w(TAG, "ESPN default scoreboard failed for $slug: ${it.message}")
            }.getOrDefault(emptyList())

            if (defaultMatches.isNotEmpty()) {
                return defaultMatches
            }
        }

        val err = lastError
        if (err != null) throw err
        return emptyList()
    }

    override suspend fun fetchTeamRecentMatches(teamId: String, league: LeagueInfo): List<MatchItem> {
        if (!teamId.startsWith("espn_team_")) return emptyList()
        val slug = league.espnSlug ?: return emptyList()
        val rawTeamId = teamId.removePrefix("espn_team_")
        val url = "$baseSite/$slug/teams/$rawTeamId/schedule"
        return runCatching {
            val body = NetworkClient.getString(url)
            parseScoreboardEvents(body, league, slug)
        }.onFailure {
            Log.w(TAG, "ESPN team schedule failed for $teamId ($slug): ${it.message}")
        }.getOrDefault(emptyList())
    }

    override suspend fun fetchLeagueStandings(league: LeagueInfo): List<StandingEntry> {
        val slugs = candidateSlugs(league)
        for (slug in slugs) {
            val url = "$baseStandings/$slug/standings"
            val rows = runCatching {
                val body = NetworkClient.getString(url)
                parseStandings(body)
            }.onFailure {
                Log.w(TAG, "ESPN standings failed for $slug: ${it.message}")
            }.getOrDefault(emptyList())
            if (rows.isNotEmpty()) return rows
        }
        return emptyList()
    }

    override suspend fun fetchEventStats(matchId: String, league: LeagueInfo): List<MatchLiveStatRow> {
        if (!matchId.startsWith("espn_")) return emptyList()
        val rawEventId = matchId.removePrefix("espn_")
        val slugs = candidateSlugs(league)
        for (slug in slugs) {
            val url = "$baseSite/$slug/summary?event=$rawEventId"
            val stats = runCatching {
                val body = NetworkClient.getString(url)
                parseSummaryStats(body)
            }.onFailure {
                Log.w(TAG, "ESPN summary stats failed for $matchId ($slug): ${it.message}")
            }.getOrDefault(emptyList())
            if (stats.isNotEmpty()) return stats
        }
        return emptyList()
    }

    private fun parseScoreboardEvents(jsonStr: String, league: LeagueInfo, usedSlug: String): List<MatchItem> {
        if (jsonStr.isBlank()) return emptyList()
        val root = JSONObject(jsonStr)
        val events = root.optJSONArray("events") ?: return emptyList()
        val leagueLabel = root.optJSONArray("leagues")
            ?.optJSONObject(0)
            ?.optString("name")
            ?.takeIf { it.isNotBlank() }
            ?: league.name

        val result = mutableListOf<MatchItem>()
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val eventId = ev.optString("id").takeIf { it.isNotBlank() } ?: continue
            val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val competitors = comp.optJSONArray("competitors") ?: continue
            if (competitors.length() < 2) continue

            val homeObj = findCompetitor(competitors, "home") ?: competitors.optJSONObject(0) ?: continue
            val awayObj = findCompetitor(competitors, "away") ?: competitors.optJSONObject(1) ?: continue

            val homeTeamObj = homeObj.optJSONObject("team") ?: continue
            val awayTeamObj = awayObj.optJSONObject("team") ?: continue

            val homeName = homeTeamObj.optString("shortDisplayName")
                .ifBlank { homeTeamObj.optString("displayName") }
                .ifBlank { homeTeamObj.optString("name") }
            val awayName = awayTeamObj.optString("shortDisplayName")
                .ifBlank { awayTeamObj.optString("displayName") }
                .ifBlank { awayTeamObj.optString("name") }
            if (homeName.isBlank() || awayName.isBlank()) continue

            val homeId = homeTeamObj.optString("id").ifBlank { homeObj.optString("id") }
            val awayId = awayTeamObj.optString("id").ifBlank { awayObj.optString("id") }

            val statusObj = comp.optJSONObject("status") ?: ev.optJSONObject("status")
            val statusType = statusObj?.optJSONObject("type")
            val state = statusType?.optString("state").orEmpty().lowercase()
            val statusName = statusType?.optString("name").orEmpty().uppercase()
            val shortDetail = statusType?.optString("shortDetail")
                ?.ifBlank { statusType.optString("detail") }
                .orEmpty()
            val completed = statusType?.optBoolean("completed", false) ?: false

            val status = when {
                statusName.contains("POSTPONE") || statusName.contains("CANCEL") || statusName.contains("SUSPEND") ->
                    MatchStatus.POSTPONED
                state == "in" || statusName.contains("IN_PROGRESS") || statusName.contains("HALFTIME") ->
                    MatchStatus.LIVE
                completed || state == "post" || statusName.contains("FINAL") || statusName.contains("FULL_TIME") ->
                    MatchStatus.COMPLETED
                else -> MatchStatus.UPCOMING
            }

            val homeScore = extractScore(homeObj, status)
            val awayScore = extractScore(awayObj, status)

            val rawDate = ev.optString("date").ifBlank { comp.optString("date") }
            val dateIso = if (rawDate.length >= 10) rawDate.substring(0, 10) else "TBD"
            val timeUtc = if (rawDate.length >= 16) rawDate.substring(11, 16) else null

            val venue = comp.optJSONObject("venue")?.optString("fullName")?.takeIf { it.isNotBlank() }
            val round = ev.optJSONObject("season")?.optString("slug")?.takeIf { it.isNotBlank() }
                ?: comp.optString("note").takeIf { it.isNotBlank() }

            val statusDetail = when {
                status == MatchStatus.LIVE -> statusObj?.optString("displayClock")?.takeIf { it.isNotBlank() }
                    ?: shortDetail.ifBlank { "LIVE" }
                status == MatchStatus.COMPLETED -> shortDetail.ifBlank { "FT" }
                status == MatchStatus.POSTPONED -> "PST"
                else -> shortDetail.ifBlank { "Scheduled" }
            }

            val compLeagueName = comp.optJSONObject("league")?.optString("name")
                ?.takeIf { it.isNotBlank() } ?: leagueLabel

            result.add(
                MatchItem(
                    id = "espn_$eventId",
                    provider = "ESPN",
                    leagueId = league.id,
                    leagueName = if (usedSlug == league.espnSlug || usedSlug == "uefa.conf") compLeagueName else league.name,
                    homeTeamId = if (homeId.isNotBlank()) "espn_team_$homeId" else "",
                    homeTeam = homeName,
                    awayTeamId = if (awayId.isNotBlank()) "espn_team_$awayId" else "",
                    awayTeam = awayName,
                    homeBadgeUrl = extractLogo(homeTeamObj),
                    awayBadgeUrl = extractLogo(awayTeamObj),
                    homeScore = homeScore,
                    awayScore = awayScore,
                    homeHalfScore = null,
                    awayHalfScore = null,
                    dateIso = dateIso,
                    timeUtc = timeUtc,
                    status = status,
                    statusDetail = statusDetail,
                    venue = venue,
                    round = round,
                )
            )
        }
        return result.distinctBy { it.id }
    }

    private fun findCompetitor(arr: JSONArray, homeAway: String): JSONObject? {
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("homeAway").equals(homeAway, ignoreCase = true)) {
                return obj
            }
        }
        return null
    }

    private fun extractScore(competitor: JSONObject, status: MatchStatus): Int? {
        if (status == MatchStatus.UPCOMING || status == MatchStatus.POSTPONED) return null
        val raw = competitor.opt("score") ?: return null
        return when (raw) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull()
            is JSONObject -> {
                val dv = raw.optString("displayValue").trim()
                dv.toIntOrNull() ?: if (raw.has("value") && !raw.isNull("value")) raw.optDouble("value").toInt() else null
            }
            else -> null
        }
    }

    private fun extractLogo(team: JSONObject): String? {
        val direct = team.optString("logo")
        if (direct.startsWith("http")) return direct
        val logos = team.optJSONArray("logos")
        if (logos != null && logos.length() > 0) {
            val href = logos.optJSONObject(0)?.optString("href").orEmpty()
            if (href.startsWith("http")) return href
        }
        return null
    }

    private fun parseStandings(jsonStr: String): List<StandingEntry> {
        if (jsonStr.isBlank()) return emptyList()
        val root = JSONObject(jsonStr)
        val entries = root.optJSONArray("children")
            ?.optJSONObject(0)
            ?.optJSONObject("standings")
            ?.optJSONArray("entries")
            ?: root.optJSONObject("standings")?.optJSONArray("entries")
            ?: return emptyList()

        val rows = mutableListOf<StandingEntry>()
        for (i in 0 until entries.length()) {
            val entry = entries.optJSONObject(i) ?: continue
            val teamObj = entry.optJSONObject("team") ?: continue
            val name = teamObj.optString("displayName").ifBlank { teamObj.optString("name") }
            if (name.isBlank()) continue
            val stats = entry.optJSONArray("stats") ?: continue
            val statMap = mutableMapOf<String, Int>()
            for (s in 0 until stats.length()) {
                val st = stats.optJSONObject(s) ?: continue
                val key = st.optString("name")
                if (key.isNotBlank() && st.has("value") && !st.isNull("value")) {
                    statMap[key] = st.optDouble("value").toInt()
                }
            }
            rows.add(
                StandingEntry(
                    rank = statMap["rank"] ?: (i + 1),
                    teamName = name,
                    played = statMap["gamesPlayed"] ?: 0,
                    win = statMap["wins"] ?: 0,
                    draw = statMap["ties"] ?: 0,
                    loss = statMap["losses"] ?: 0,
                    goalsFor = statMap["pointsFor"] ?: 0,
                    goalsAgainst = statMap["pointsAgainst"] ?: 0,
                    points = statMap["points"] ?: 0,
                )
            )
        }
        return rows.sortedBy { it.rank }
    }

    private fun parseSummaryStats(jsonStr: String): List<MatchLiveStatRow> {
        if (jsonStr.isBlank()) return emptyList()
        val root = JSONObject(jsonStr)
        val teams = root.optJSONObject("boxscore")?.optJSONArray("teams") ?: return emptyList()
        if (teams.length() < 2) return emptyList()

        var homeObj = teams.optJSONObject(0)
        var awayObj = teams.optJSONObject(1)
        // Ensure home/away order matches homeAway flag if present
        if (homeObj?.optString("homeAway").equals("away", true)) {
            val tmp = homeObj
            homeObj = awayObj
            awayObj = tmp
        }

        val homeStats = homeObj?.optJSONArray("statistics") ?: return emptyList()
        val awayStats = awayObj?.optJSONArray("statistics") ?: return emptyList()
        if (homeStats.length() == 0 || awayStats.length() == 0) return emptyList()

        val awayByName = mutableMapOf<String, String>()
        for (i in 0 until awayStats.length()) {
            val st = awayStats.optJSONObject(i) ?: continue
            val name = st.optString("name")
            val valStr = st.optString("displayValue")
            if (name.isNotBlank() && valStr.isNotBlank()) {
                awayByName[name] = valStr
            }
        }

        val wanted = mapOf(
            "possessionPct" to "Possession",
            "totalShots" to "Total Shots",
            "shotsOnTarget" to "Shots on Target",
            "wonCorners" to "Corners",
            "foulsCommitted" to "Fouls Committed",
            "yellowCards" to "Yellow Cards",
            "redCards" to "Red Cards",
            "saves" to "Saves",
            "accuratePasses" to "Accurate Passes",
            "offsides" to "Offsides",
        )

        val rows = mutableListOf<MatchLiveStatRow>()
        for (i in 0 until homeStats.length()) {
            val st = homeStats.optJSONObject(i) ?: continue
            val name = st.optString("name")
            val label = wanted[name] ?: st.optString("label").takeIf { it.isNotBlank() } ?: continue
            val hVal = st.optString("displayValue").trim()
            val aVal = awayByName[name]?.trim() ?: continue
            if (hVal.isBlank() || aVal.isBlank()) continue
            val hNum = hVal.replace("%", "").toFloatOrNull() ?: 0f
            val aNum = aVal.replace("%", "").toFloatOrNull() ?: 0f
            val total = hNum + aNum
            rows.add(
                MatchLiveStatRow(
                    label = label,
                    homeValue = if (name == "possessionPct" && !hVal.endsWith("%")) "$hVal%" else hVal,
                    awayValue = if (name == "possessionPct" && !aVal.endsWith("%")) "$aVal%" else aVal,
                    homeFraction = if (total > 0f) (hNum / total).coerceIn(0.05f, 0.95f) else 0.5f,
                    available = true,
                )
            )
        }
        return rows
    }
}

// ---- OpenLigaDB Free Keyless Provider (Case-Insensitive Parser) ----
class OpenLigaDbProvider : FootballDataProvider {
    override val providerName: String = "OpenLigaDB"

    override suspend fun fetchLeagueMatches(league: LeagueInfo): List<MatchItem> {
        val shortcut = league.openLigaShortcut ?: return emptyList()
        val url = "https://api.openligadb.de/getmatchdata/$shortcut"
        return runCatching {
            val body = NetworkClient.getString(url)
            parseMatches(body, league)
        }.onFailure {
            Log.w(TAG, "OpenLigaDB failed for $shortcut: ${it.message}")
        }.getOrDefault(emptyList())
    }

    private fun parseMatches(jsonStr: String, league: LeagueInfo): List<MatchItem> {
        if (jsonStr.isBlank()) return emptyList()
        val arr = JSONArray(jsonStr)
        val result = mutableListOf<MatchItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            // OpenLigaDB returns camelCase (matchId), with legacy fallback (matchID)
            val id = when {
                obj.has("matchId") -> obj.optLong("matchId", -1L)
                obj.has("matchID") -> obj.optLong("matchID", -1L)
                else -> -1L
            }
            if (id <= 0L) continue

            val t1 = obj.optJSONObject("team1") ?: continue
            val t2 = obj.optJSONObject("team2") ?: continue
            val t1Name = t1.optString("teamName").ifBlank { t1.optString("shortName") }
            val t2Name = t2.optString("teamName").ifBlank { t2.optString("shortName") }
            if (t1Name.isBlank() || t2Name.isBlank()) continue

            val results = obj.optJSONArray("matchResults")
            var ftHome: Int? = null
            var ftAway: Int? = null
            var htHome: Int? = null
            var htAway: Int? = null
            if (results != null) {
                for (r in 0 until results.length()) {
                    val res = results.optJSONObject(r) ?: continue
                    val rtId = if (res.has("resultTypeId")) res.optInt("resultTypeId") else res.optInt("resultTypeID")
                    val p1 = if (res.has("pointsTeam1") && !res.isNull("pointsTeam1")) res.optInt("pointsTeam1") else null
                    val p2 = if (res.has("pointsTeam2") && !res.isNull("pointsTeam2")) res.optInt("pointsTeam2") else null
                    if (rtId == 2) {
                        ftHome = p1
                        ftAway = p2
                    } else if (rtId == 1) {
                        htHome = p1
                        htAway = p2
                    }
                }
                if (ftHome == null && results.length() > 0) {
                    val last = results.optJSONObject(results.length() - 1)
                    if (last != null) {
                        ftHome = if (last.has("pointsTeam1") && !last.isNull("pointsTeam1")) last.optInt("pointsTeam1") else null
                        ftAway = if (last.has("pointsTeam2") && !last.isNull("pointsTeam2")) last.optInt("pointsTeam2") else null
                    }
                }
            }

            val finished = obj.optBoolean("matchIsFinished", false)
            val hasScore = ftHome != null && ftAway != null
            val status = when {
                finished -> MatchStatus.COMPLETED
                hasScore -> MatchStatus.LIVE
                else -> MatchStatus.UPCOMING
            }

            val dt = obj.optString("matchDateTimeUTC").ifBlank { obj.optString("matchDateTime") }
            val datePart = if (dt.length >= 10) dt.substring(0, 10) else "TBD"
            val timePart = if (dt.length >= 16) dt.substring(11, 16) else null

            val loc = obj.optJSONObject("location")
            val venue = loc?.optString("locationStadium")?.takeIf { it.isNotBlank() }
                ?: loc?.optString("locationCity")?.takeIf { it.isNotBlank() }
            val round = obj.optJSONObject("group")?.optString("groupName")?.takeIf { it.isNotBlank() }

            val t1Id = if (t1.has("teamId")) t1.optLong("teamId") else t1.optLong("teamID")
            val t2Id = if (t2.has("teamId")) t2.optLong("teamId") else t2.optLong("teamID")

            result.add(
                MatchItem(
                    id = "ol_$id",
                    provider = providerName,
                    leagueId = league.id,
                    leagueName = league.name,
                    homeTeamId = "ol_$t1Id",
                    homeTeam = t1Name,
                    awayTeamId = "ol_$t2Id",
                    awayTeam = t2Name,
                    homeBadgeUrl = t1.optString("teamIconUrl").takeIf { it.startsWith("http") },
                    awayBadgeUrl = t2.optString("teamIconUrl").takeIf { it.startsWith("http") },
                    homeScore = ftHome,
                    awayScore = ftAway,
                    homeHalfScore = htHome,
                    awayHalfScore = htAway,
                    dateIso = datePart,
                    timeUtc = timePart,
                    status = status,
                    statusDetail = when (status) {
                        MatchStatus.COMPLETED -> "FT"
                        MatchStatus.LIVE -> "LIVE"
                        else -> "Scheduled"
                    },
                    venue = venue,
                    round = round,
                )
            )
        }
        return result
    }

    override suspend fun fetchTeamRecentMatches(teamId: String, league: LeagueInfo): List<MatchItem> = emptyList()
    override suspend fun fetchLeagueStandings(league: LeagueInfo): List<StandingEntry> = emptyList()
    override suspend fun fetchEventStats(matchId: String, league: LeagueInfo): List<MatchLiveStatRow> = emptyList()
}

// ---- TheSportsDB Free Public API Backup (key 123) ----
class TheSportsDbProvider : FootballDataProvider {
    override val providerName: String = "TheSportsDB"
    private val baseUrl = "https://www.thesportsdb.com/api/v1/json/123"

    override suspend fun fetchLeagueMatches(league: LeagueInfo): List<MatchItem> {
        if (league.tsdbId.isBlank()) return emptyList()
        val upcoming = runCatching {
            parseEvents(NetworkClient.getString("$baseUrl/eventsnextleague.php?id=${league.tsdbId}"), "events", league)
        }.onFailure {
            Log.w(TAG, "TheSportsDB next failed for ${league.id}: ${it.message}")
        }.getOrDefault(emptyList())

        val past = runCatching {
            parseEvents(NetworkClient.getString("$baseUrl/eventspastleague.php?id=${league.tsdbId}"), "events", league)
        }.onFailure {
            Log.w(TAG, "TheSportsDB past failed for ${league.id}: ${it.message}")
        }.getOrDefault(emptyList())

        return (upcoming + past).distinctBy { it.id }
    }

    override suspend fun fetchTeamRecentMatches(teamId: String, league: LeagueInfo): List<MatchItem> {
        if (teamId.isBlank() || teamId.startsWith("ol_") || teamId.startsWith("espn_")) return emptyList()
        return runCatching {
            parseEvents(NetworkClient.getString("$baseUrl/eventslast.php?id=$teamId"), "results", league)
        }.onFailure {
            Log.w(TAG, "TheSportsDB team last failed for $teamId: ${it.message}")
        }.getOrDefault(emptyList())
    }

    override suspend fun fetchLeagueStandings(league: LeagueInfo): List<StandingEntry> {
        if (league.tsdbId.isBlank()) return emptyList()
        for (season in listOf("2026-2027", "2025-2026", "2024-2025")) {
            val rows = runCatching {
                val body = NetworkClient.getString("$baseUrl/lookuptable.php?l=${league.tsdbId}&s=$season")
                parseStandings(body)
            }.getOrDefault(emptyList())
            if (rows.isNotEmpty()) return rows
        }
        return emptyList()
    }

    override suspend fun fetchEventStats(matchId: String, league: LeagueInfo): List<MatchLiveStatRow> {
        if (matchId.startsWith("ol_") || matchId.startsWith("espn_")) return emptyList()
        return runCatching {
            val body = NetworkClient.getString("$baseUrl/lookupeventstats.php?id=$matchId")
            val root = JSONObject(body)
            val arr = root.optJSONArray("eventstats") ?: return@runCatching emptyList()
            val out = mutableListOf<MatchLiveStatRow>()
            for (i in 0 until arr.length()) {
                val st = arr.optJSONObject(i) ?: continue
                val label = st.optString("strStat").takeIf { it.isNotBlank() } ?: continue
                val h = st.optString("intHome").trim()
                val a = st.optString("intAway").trim()
                if (h.isBlank() || a.isBlank()) continue
                val hNum = h.replace("%", "").toFloatOrNull() ?: 0f
                val aNum = a.replace("%", "").toFloatOrNull() ?: 0f
                val total = hNum + aNum
                out.add(
                    MatchLiveStatRow(
                        label = label,
                        homeValue = h,
                        awayValue = a,
                        homeFraction = if (total > 0f) (hNum / total).coerceIn(0.05f, 0.95f) else 0.5f,
                        available = true,
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun parseEvents(jsonStr: String, arrayKey: String, fallbackLeague: LeagueInfo): List<MatchItem> {
        if (jsonStr.isBlank() || !jsonStr.trimStart().startsWith("{")) return emptyList()
        val root = JSONObject(jsonStr)
        val arr = root.optJSONArray(arrayKey) ?: return emptyList()
        val out = mutableListOf<MatchItem>()
        for (i in 0 until arr.length()) {
            val ev = arr.optJSONObject(i) ?: continue
            val sport = ev.optString("strSport")
            if (sport.isNotBlank() && !sport.equals("Soccer", true)) continue
            val id = ev.optString("idEvent").takeIf { it.isNotBlank() } ?: continue
            val home = ev.optString("strHomeTeam").takeIf { it.isNotBlank() } ?: continue
            val away = ev.optString("strAwayTeam").takeIf { it.isNotBlank() } ?: continue
            val hs = ev.optString("intHomeScore").toIntOrNull()
            val asScore = ev.optString("intAwayScore").toIntOrNull()
            val statusRaw = ev.optString("strStatus").uppercase()
            val postponed = ev.optString("strPostponed").equals("yes", true)
            val status = when {
                postponed || statusRaw.contains("PST") || statusRaw.contains("CANC") -> MatchStatus.POSTPONED
                statusRaw.contains("LIVE") || statusRaw.contains("1H") || statusRaw.contains("2H") || statusRaw.contains("HT") || statusRaw.contains("'") -> MatchStatus.LIVE
                statusRaw.contains("FT") || statusRaw.contains("AET") || statusRaw.contains("PEN") || (hs != null && asScore != null) -> MatchStatus.COMPLETED
                else -> MatchStatus.UPCOMING
            }
            out.add(
                MatchItem(
                    id = id,
                    provider = providerName,
                    leagueId = fallbackLeague.id,
                    leagueName = ev.optString("strLeague").ifBlank { fallbackLeague.name },
                    homeTeamId = ev.optString("idHomeTeam"),
                    homeTeam = home,
                    awayTeamId = ev.optString("idAwayTeam"),
                    awayTeam = away,
                    homeBadgeUrl = ev.optString("strHomeTeamBadge").takeIf { it.startsWith("http") },
                    awayBadgeUrl = ev.optString("strAwayTeamBadge").takeIf { it.startsWith("http") },
                    homeScore = hs,
                    awayScore = asScore,
                    homeHalfScore = null,
                    awayHalfScore = null,
                    dateIso = ev.optString("dateEvent").ifBlank { "TBD" },
                    timeUtc = ev.optString("strTime").takeIf { it.length >= 5 }?.substring(0, 5),
                    status = status,
                    statusDetail = statusRaw.ifBlank { if (status == MatchStatus.COMPLETED) "FT" else "Scheduled" },
                    venue = ev.optString("strVenue").takeIf { it.isNotBlank() },
                    round = ev.optString("intRound").takeIf { it.isNotBlank() }?.let { "Round $it" },
                )
            )
        }
        return out
    }

    private fun parseStandings(jsonStr: String): List<StandingEntry> {
        if (jsonStr.isBlank() || !jsonStr.trimStart().startsWith("{")) return emptyList()
        val arr = JSONObject(jsonStr).optJSONArray("table") ?: return emptyList()
        val out = mutableListOf<StandingEntry>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val rank = row.optString("intRank").toIntOrNull() ?: continue
            val team = row.optString("strTeam").takeIf { it.isNotBlank() } ?: continue
            out.add(
                StandingEntry(
                    rank = rank,
                    teamName = team,
                    played = row.optString("intPlayed").toIntOrNull() ?: 0,
                    win = row.optString("intWin").toIntOrNull() ?: 0,
                    draw = row.optString("intDraw").toIntOrNull() ?: 0,
                    loss = row.optString("intLoss").toIntOrNull() ?: 0,
                    goalsFor = row.optString("intGoalsFor").toIntOrNull() ?: 0,
                    goalsAgainst = row.optString("intGoalsAgainst").toIntOrNull() ?: 0,
                    points = row.optString("intPoints").toIntOrNull() ?: 0,
                )
            )
        }
        return out
    }
}
