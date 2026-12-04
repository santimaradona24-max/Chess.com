package com.chessvision.lab

import java.net.URL
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import org.json.JSONArray
import org.json.JSONObject

internal class HistoryRequestFailure(val status: Int) : Exception("History request failed ($status)")
internal class HistorySession(val owner: String, val access: String, val refresh: String, val expiresAt: Long)
internal data class HistoryResponse(val status: Int, val body: String)
internal fun interface HistoryTransport {
    fun post(path: String, headers: Map<String, String>, body: String): HistoryResponse
}

internal class HistoryHttpsTransport : HistoryTransport {
    override fun post(path: String, headers: Map<String, String>, body: String): HistoryResponse {
        require(path in setOf(HistoryProtocol.PASSWORD, HistoryProtocol.REFRESH, HistoryProtocol.SIGNUP, HistoryProtocol.INSERT, HistoryProtocol.LOGOUT))
        val c = URL("https://direxhglibvwwlidczwg.supabase.co$path").openConnection() as HttpsURLConnection
        return try {
            c.instanceFollowRedirects = false
            c.requestMethod = "POST"
            c.connectTimeout = 8_000
            c.readTimeout = 10_000
            c.useCaches = false
            headers.forEach { (k,v) -> c.setRequestProperty(k,v) }
            val bytes = body.toByteArray(Charsets.UTF_8)
            if (bytes.isNotEmpty()) {
                c.doOutput = true
                c.setFixedLengthStreamingMode(bytes.size)
                c.outputStream.use { it.write(bytes) }
            }
            val status = c.responseCode
            // An error body may echo sensitive content. Never capture or surface it.
            val response = if (status in 200..299 && (path == HistoryProtocol.PASSWORD || path == HistoryProtocol.REFRESH || path == HistoryProtocol.SIGNUP))
                c.inputStream.use { input ->
                    val b = ByteArray(65_537)
                    var used = 0
                    while (used < b.size) {
                        val next = input.read(b, used, b.size - used)
                        if (next < 0) break
                        used += next
                    }
                    require(used <= 65_536)
                    String(b, 0, used, Charsets.UTF_8)
                } else ""
            HistoryResponse(status, response)
        } finally { c.disconnect() }
    }
}

internal class HistoryProtocol(
    publishableKey: String,
    private val transport: HistoryTransport = HistoryHttpsTransport(),
    private val now: () -> Long = { System.currentTimeMillis() / 1000L }
) {
    init { require(publishableKey.matches(Regex("sb_publishable_[A-Za-z0-9_-]+"))) { "A Supabase publishable key is required" } }
    private val headers = mapOf("apikey" to publishableKey, "Content-Type" to "application/json", "Accept" to "application/json")

    fun signIn(email: String, password: String): HistorySession {
        require(email.isNotBlank() && password.isNotEmpty())
        return auth(PASSWORD, JSONObject().put("email", email.trim()).put("password", password))
    }
    /** Returns null when GoTrue requires external confirmation; never implies delivery. */
    fun signUp(email: String, password: String): HistorySession? {
        require(email.isNotBlank() && password.isNotEmpty())
        val data=JSONObject(send(SIGNUP,JSONObject().put("email",email.trim()).put("password",password).toString()))
        if (data.isNull("access_token") || data.optString("access_token").isBlank()) return null
        return parseSession(data)
    }
    fun refresh(previous: HistorySession): HistorySession = auth(REFRESH, JSONObject().put("refresh_token",previous.refresh))
        .also { check(it.owner == previous.owner) }
    fun signOut(session: HistorySession) { send(LOGOUT, "", mapOf("Authorization" to "Bearer ${session.access}")) }
    fun upload(session: HistorySession, owner: String, payload: String) {
        check(session.owner == owner)
        send(INSERT, payload, mapOf("Authorization" to "Bearer ${session.access}",
            "Prefer" to "resolution=ignore-duplicates,return=minimal"))
    }
    private fun auth(path: String, body: JSONObject): HistorySession = parseSession(JSONObject(send(path, body.toString())))
    private fun parseSession(data: JSONObject): HistorySession {
        val user = data.getJSONObject("user")
        check(!user.optBoolean("is_anonymous", false))
        val owner = user.getString("id").also { require(UUID.fromString(it).toString() == it) }
        val access = data.getString("access_token").also { require(it.isNotBlank()) }
        val refresh = data.getString("refresh_token").also { require(it.isNotBlank()) }
        val duration = data.getLong("expires_in").also { require(it in 1..31_536_000) }
        return HistorySession(owner,access,refresh,now()+duration)
    }
    private fun send(path: String, body: String, extra: Map<String, String> = emptyMap()): String =
        transport.post(path,headers+extra,body).let { if (it.status !in 200..299) throw HistoryRequestFailure(it.status); it.body }

    companion object {
        const val PASSWORD = "/auth/v1/token?grant_type=password"
        const val REFRESH = "/auth/v1/token?grant_type=refresh_token"
        const val SIGNUP = "/auth/v1/signup"
        const val LOGOUT = "/auth/v1/logout?scope=local"
        const val INSERT = "/rest/v1/practice_games?on_conflict=owner_id%2Cgame_id"
        fun payload(game: FinishedPractice, engineVersion: String): String {
            require(UUID.fromString(game.id).toString() == game.id && engineVersion.length in 1..120)
            require(game.moves.size in 1..2048)
            val moves=JSONArray()
            game.moves.forEach { m ->
                moves.put(JSONObject().put("uci",m.uci).put("position",m.position).put("actor",m.actor)
                    .put("maia",m.maia ?: JSONObject.NULL).put("stockfish",m.stockfish ?: JSONObject.NULL)
                    .put("reason",m.reason ?: JSONObject.NULL))
            }
            return JSONObject().put("game_id",game.id).put("player_color",game.color).put("result",game.result)
                .put("end_reason",game.endReason).put("engine_version",engineVersion).put("moves",moves).toString()
                .also { require(it.toByteArray(Charsets.UTF_8).size <= 1_000_000) }
        }
    }
}
