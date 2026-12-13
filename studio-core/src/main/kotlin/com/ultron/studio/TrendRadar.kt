package com.ultron.studio

data class TrendChannelProfile(
    val channelId: String,
    val niche: String,
    val languageCode: String
) {
    init {
        require(channelId.isNotBlank()) { "Channel ID cannot be blank." }
        require(niche.isNotBlank()) { "Channel niche cannot be blank." }
        require(languageCode.isNotBlank()) { "Channel language cannot be blank." }
    }
}

data class TrendVideo(
    val videoId: String,
    val title: String,
    val channelTitle: String,
    val publishedAtEpochMillis: Long,
    val viewCount: Long?,
    val languageCode: String,
    val description: String = "",
    val tags: List<String> = emptyList()
)

data class TrendTopic(
    val title: String,
    val languageCode: String,
    val sourceVideos: List<TrendVideo>,
    val recentSimilarVideoCount: Int,
    val saturationThreshold: Int = 15
) {
    init {
        require(title.isNotBlank()) { "Trend topic title cannot be blank." }
        require(recentSimilarVideoCount >= 0) { "Similar-video count cannot be negative." }
        require(saturationThreshold > 0) { "Saturation threshold must be positive." }
    }

    val isSaturated: Boolean get() = recentSimilarVideoCount >= saturationThreshold
}

/** Official-API-backed India trend discovery. Implementations must tolerate network/quota failure. */
fun interface TrendSource {
    suspend fun discoverIndia(profile: TrendChannelProfile): List<TrendTopic>
}
