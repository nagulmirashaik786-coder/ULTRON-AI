package com.ultron.ai.studio

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.ultron.studio.StudioJob
import com.ultron.studio.StudioJobStatus
import com.ultron.studio.StudioJobStore
import com.ultron.studio.VideoFormat
import org.json.JSONArray

@Entity(
    tableName = "studio_jobs",
    indices = [Index(value = ["channelId", "createdAtEpochMillis"])]
)
data class StudioJobEntity(
    @PrimaryKey val id: String,
    val topic: String,
    val budgetLimitMinor: Long,
    val estimatedCostMinor: Long,
    val status: String,
    val channelId: String,
    val format: String,
    val aspectRatio: String,
    val durationSeconds: Int,
    val script: String?,
    val scriptBody: String?,
    val hookOptionsJson: String,
    val selectedHookIndex: Int,
    val audioFile: String?,
    val visualFilesJson: String,
    val videoFile: String?,
    val publishedUrl: String?,
    val createdAtEpochMillis: Long,
    val error: String?
)

@Dao
interface StudioJobDao {
    @Upsert
    suspend fun upsert(job: StudioJobEntity)

    @Query("SELECT * FROM studio_jobs WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): StudioJobEntity?

    @Query("SELECT * FROM studio_jobs ORDER BY createdAtEpochMillis DESC")
    suspend fun getAll(): List<StudioJobEntity>
}

@Database(entities = [StudioJobEntity::class], version = 1, exportSchema = false)
abstract class StudioRoomDatabase : RoomDatabase() {
    abstract fun studioJobDao(): StudioJobDao

    companion object {
        @Volatile private var instance: StudioRoomDatabase? = null

        fun get(context: Context): StudioRoomDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioRoomDatabase::class.java,
                    "ultron_studio.db"
                ).build().also { instance = it }
            }
    }
}

class RoomStudioJobStore(private val dao: StudioJobDao) : StudioJobStore {
    override suspend fun save(job: StudioJob) {
        dao.upsert(job.toEntity())
    }

    override suspend fun get(id: String): StudioJob? = dao.findById(id)?.toModel()

    override suspend fun all(): List<StudioJob> = dao.getAll().map(StudioJobEntity::toModel)
}

fun createRoomStudioJobStore(context: Context): RoomStudioJobStore =
    RoomStudioJobStore(StudioRoomDatabase.get(context).studioJobDao())

private fun StudioJob.toEntity() = StudioJobEntity(
    id = id,
    topic = topic,
    budgetLimitMinor = budgetLimitMinor,
    estimatedCostMinor = estimatedCostMinor,
    status = status.name,
    channelId = channelId,
    format = format.name,
    aspectRatio = aspectRatio,
    durationSeconds = durationSeconds,
    script = script,
    scriptBody = scriptBody,
    hookOptionsJson = hookOptions.toJson(),
    selectedHookIndex = selectedHookIndex,
    audioFile = audioFile,
    visualFilesJson = visualFiles.toJson(),
    videoFile = videoFile,
    publishedUrl = publishedUrl,
    createdAtEpochMillis = createdAtEpochMillis,
    error = error
)

private fun StudioJobEntity.toModel() = StudioJob(
    id = id,
    topic = topic,
    budgetLimitMinor = budgetLimitMinor,
    estimatedCostMinor = estimatedCostMinor,
    status = runCatching { StudioJobStatus.valueOf(status) }.getOrDefault(StudioJobStatus.FAILED),
    channelId = channelId,
    format = runCatching { VideoFormat.valueOf(format) }.getOrDefault(VideoFormat.SHORT),
    aspectRatio = aspectRatio,
    durationSeconds = durationSeconds,
    script = script,
    scriptBody = scriptBody,
    hookOptions = hookOptionsJson.fromJson(),
    selectedHookIndex = selectedHookIndex,
    audioFile = audioFile,
    visualFiles = visualFilesJson.fromJson(),
    videoFile = videoFile,
    publishedUrl = publishedUrl,
    createdAtEpochMillis = createdAtEpochMillis,
    error = error
)

private fun List<String>.toJson(): String =
    JSONArray().apply { forEach { put(it) } }.toString()

private fun String.fromJson(): List<String> = runCatching {
    val array = JSONArray(this)
    (0 until array.length()).mapNotNull { index -> array.optString(index).takeIf(String::isNotBlank) }
}.getOrDefault(emptyList())
