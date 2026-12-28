package com.valora.engine.net

/**
 * How we introduce ourselves to YouTube. [fields] are added to `context.client` as they are.
 *
 * Names, versions and user agents are the public values that yt-dlp (public domain) documents; they change over time, so
 * the app can replace them from a remote config without an update.
 */
class ClientProfile(
    val clientName: String,
    val clientId: Int,
    val clientVersion: String,
    /** Asked for at every request: the browser-like agents come from [BrowserAgents], which the app fills at start. */
    private val agent: () -> String,
    val host: String = "www.youtube.com",
    val fields: Map<String, Any> = emptyMap(),
    /** Cookies and the SAPISID hash are only understood by the web/tv clients. */
    val acceptsLogin: Boolean = false,
) {
    constructor(
        clientName: String,
        clientId: Int,
        clientVersion: String,
        userAgent: String,
        host: String = "www.youtube.com",
        fields: Map<String, Any> = emptyMap(),
        acceptsLogin: Boolean = false,
    ) : this(clientName, clientId, clientVersion, { userAgent }, host, fields, acceptsLogin)

    val userAgent: String get() = agent()

    val origin: String get() = "https://$host"

    /** Distinct key per client+version so TVHTML5 variants are tracked independently in exclusion caches. */
    val idKey: String get() = "$clientName:$clientVersion"

    override fun toString(): String = "ClientProfile($clientName $clientVersion)"
}

object Clients {
    /** YouTube Music website: search, browse pages, queue, lyrics, library. */
    val WEB_MUSIC =
        ClientProfile(
            clientName = "WEB_REMIX",
            clientId = 67,
            clientVersion = "1.20260707.12.00",
            agent = { BrowserAgents.chrome140 },
            host = "music.youtube.com",
            acceptsLogin = true,
        )

    /** The YouTube website: only used for song details (description, views), never for streams. */
    val WEB =
        ClientProfile(
            clientName = "WEB",
            clientId = 1,
            clientVersion = "2.20260701.00.00",
            agent = { BrowserAgents.chrome140 },
            host = "www.youtube.com",
        )

    /** Apple Vision Pro app: plain audio URLs (Opus and AAC) without a PO token or the JS player. */
    val VISION_OS =
        ClientProfile(
            clientName = "VISIONOS",
            clientId = 101,
            clientVersion = "1.02",
            userAgent =
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            fields =
                mapOf(
                    "deviceMake" to "Apple",
                    "deviceModel" to "RealityDevice17,1",
                    "osName" to "visionOS",
                    "osVersion" to "26.5.23O471",
                ),
        )

    /** Samsung Smart TV (Tizen): primary yt-dlp late-2026 default client returning direct playable audio URLs. */
    val TV_SAMSUNG =
        ClientProfile(
            clientName = "TVHTML5",
            clientId = 7,
            clientVersion = "5.20260707",
            userAgent = "Mozilla/5.0 (SMART-TV; Linux; Tizen 2.4.0) AppleWebKit/538.1 (KHTML, like Gecko) Version/2.4.0 TV Safari/538.1",
            fields =
                mapOf(
                    "deviceMake" to "Samsung",
                    "deviceModel" to "UKS9800",
                ),
        )

    /** YouTube Studio for iOS: plain AAC URLs without a PO token. */
    val IOS_PRODUCER =
        ClientProfile(
            clientName = "IOS_PRODUCER",
            clientId = 92,
            clientVersion = "0.147.945",
            userAgent = "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            fields =
                mapOf(
                    "deviceMake" to "Apple",
                    "deviceModel" to "iPhone16,2",
                    "osName" to "iPhone",
                    "osVersion" to "18.3.2.22D82",
                ),
        )

    /** Android VR (Quest 3): direct Opus/AAC streams without PO token when Apple/TV clients are throttled. */
    val ANDROID_VR =
        ClientProfile(
            clientName = "ANDROID_VR",
            clientId = 28,
            clientVersion = "1.65.10",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            fields =
                mapOf(
                    "deviceMake" to "Oculus",
                    "deviceModel" to "Quest 3",
                    "osName" to "Android",
                    "osVersion" to "12L",
                    "androidSdkVersion" to 32,
                ),
        )

    /** Downgraded Samsung Smart TV client (accepts login cookies for age/region-gated tracks). */
    val TV_DOWNGRADED =
        ClientProfile(
            clientName = "TVHTML5",
            clientId = 7,
            clientVersion = "5.20220918",
            userAgent = "Mozilla/5.0 (SMART-TV; Linux; Tizen 2.4.0) AppleWebKit/538.1 (KHTML, like Gecko) Version/2.4.0 TV Safari/538.1",
            fields =
                mapOf(
                    "deviceMake" to "Samsung",
                    "deviceModel" to "UKS9800",
                ),
            acceptsLogin = true,
        )

    /** Embedded TV player: resilient fallback for age/login-gated tracks without PO token. */
    val TV_EMBEDDED =
        ClientProfile(
            clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            clientId = 85,
            clientVersion = "2.0",
            userAgent = "Mozilla/5.0 (SMART-TV; Linux; Tizen 2.4.0) AppleWebKit/538.1 (KHTML, like Gecko) Version/2.4.0 TV Safari/538.1",
            fields =
                mapOf(
                    "clientScreen" to "EMBED",
                ),
            acceptsLogin = true,
        )

    /** Order in which the player is asked for a song's audio (6 resilient clients). */
    val PLAYBACK_ORDER: List<ClientProfile> = listOf(VISION_OS, TV_SAMSUNG, ANDROID_VR, IOS_PRODUCER, TV_DOWNGRADED, TV_EMBEDDED)
}
