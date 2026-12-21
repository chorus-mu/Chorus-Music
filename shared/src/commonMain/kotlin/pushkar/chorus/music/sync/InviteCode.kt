package pushkar.chorus.music.sync


data class ParsedInvite(val serverUrl: String, val code: String)

fun makeSyncInvite(serverUrl: String, code: String): String {
    val cleanCode = code.trim().uppercase()
    val cleanServer = serverUrl.trim()
    if (cleanServer.isEmpty()) return cleanCode
    val host = cleanServer
        .removePrefix("wss://")
        .removePrefix("ws://")
        .removeSuffix("/ws")
    return "$cleanCode@$host"
}

fun parseSyncInvite(raw: String): ParsedInvite? {
    val s = raw.trim()
    if (s.isEmpty()) return null
    val at = s.lastIndexOf('@')
    if (at < 0) return ParsedInvite(serverUrl = "", code = s.uppercase())
    var server = s.substring(at + 1).trim()
    if (!server.startsWith("wss://") && !server.startsWith("ws://")) {
        server = "wss://$server"
    }
    val withoutScheme = server.removePrefix("wss://").removePrefix("ws://")
    if (!withoutScheme.contains('/')) {
        server += "/ws"
    }
    val code = s.substring(0, at).trim().uppercase()
    if (code.isEmpty()) return null
    return ParsedInvite(serverUrl = server, code = code)
}
