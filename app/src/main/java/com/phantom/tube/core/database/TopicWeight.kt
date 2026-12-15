package com.phantom.tube.core.database

/**
 * On-device taste weight for the recommendation engine.
 * Key formats: "cat:<category>", "ch:<channelId>", "kw:<keyword>".
 * Context buckets use the same key plus "@<bucket>", e.g. "cat:music@night".
 */
data class TopicWeight(
    val key: String,
    val score: Float,
    val updatedAt: Long
)

interface RecoDao {
    suspend fun get(key: String): TopicWeight?
    suspend fun put(weight: TopicWeight)
    suspend fun all(): List<TopicWeight>
    suspend fun delete(key: String)
    suspend fun clearAll()
}
