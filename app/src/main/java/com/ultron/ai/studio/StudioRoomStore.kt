package com.ultron.ai.studio

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.ultron.studio.CaptionWord
import com.ultron.studio.StudioJob
import com.ultron.studio.StudioJobStatus
import com.ultron.studio.StudioJobStore
import com.ultron.studio.StudioAuditEvent
import com.ultron.studio.StudioAuditLog
import com.ultron.studio.StudioLearningRecord
import com.ultron.studio.StudioLearningLog
import com.ultron.studio.VideoFormat
import com.ultron.studio.VisualAsset
import org.json.JSONArray
import org.json.JSONObject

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
    val captionsJson: String,
    val visualAssetsJson: String,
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

@Entity(
    tableName = "studio_audit",
    indices = [Index(value = ["jobId", "createdAtEpochMillis"])]
)
data class StudioAuditEntity(
    @PrimaryKey val id: String,
    val jobId: String,
    val channelId: String,
    val eventType: String,
    val details: String,
    val createdAtEpochMillis: Long
)

@Dao
interface StudioAuditDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: StudioAuditEntity)

    @Query("SELECT * FROM studio_audit WHERE jobId = :jobId ORDER BY createdAtEpochMillis ASC")
    suspend fun eventsForJob(jobId: String): List<StudioAuditEntity>
}

@Entity(
    tableName = "studio_learning",
    indices = [Index(value = ["channelId", "createdAtEpochMillis"])]
)
data class StudioLearningEntity(
    @PrimaryKey val id: String,
    val jobId: String,
    val channelId: String,
    val topic: String,
    val eventType: String,
    val selectedHookIndex: Int,
    val createdAtEpochMillis: Long
)

@Dao
interface StudioLearningDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(record: StudioLearningEntity)

    @Query("SELECT * FROM studio_learning WHERE channelId = :channelId ORDER BY createdAtEpochMillis DESC")
    suspend fun recordsForChannel(channelId: String): List<StudioLearningEntity>
}

@Database(entities = [StudioJobEntity::class, StudioAuditEntity::class, StudioLearningEntity::class], version = 1, exportSchema = false)
abstract class StudioRoomDatabase : RoomDatabase() {
    abstract fun studioJobDao(): StudioJobDao
    abstract fun studioAuditDao(): StudioAuditDao
    abstract fun studioLearningDao(): StudioLearningDao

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

class RoomStudioAuditLog(private val dao: StudioAuditDao) : StudioAuditLog {
    override suspend fun append(event: StudioAuditEvent) {
        dao.insert(
            StudioAuditEntity(
                id = event.id,
                jobId = event.jobId,
                channelId = event.channelId,
                eventType = event.eventType,
                details = event.details,
                createdAtEpochMillis = event.createdAtEpochMillis
            )
        )
    }
}

fun createRoomStudioAuditLog(context: Context): RoomStudioAuditLog =
    RoomStudioAuditLog(StudioRoomDatabase.get(context).studioAuditDao())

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
    hookOptionsJson = hookOptions.toStringListJson(),
    selectedHookIndex = selectedHookIndex,
    audioFile = audioFile,
    captionsJson = captions.toCaptionsJson(),
    visualAssetsJson = visualAssets.toVisualAssetsJson(),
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
    captions = captionsJson.fromCaptionsJson(),
    visualAssets = visualAssetsJson.fromVisualAssetsJson(),
    videoFile = videoFile,
    publishedUrl = publishedUrl,
    createdAtEpochMillis = createdAtEpochMillis,
    error = error
)

private fun List<String>.toStringListJson(): String =
    JSONArray().apply { forEach { put(it) } }.toString()

private fun String.fromJson(): List<String> = runCatching {
    val array = JSONArray(this)
    (0 until array.length()).mapNotNull { index -> array.optString(index).takeIf(String::isNotBlank) }
}.getOrDefault(emptyList())

private fun List<CaptionWord>.toCaptionsJson(): String =
    JSONArray().apply {
        forEach { caption ->
            put(JSONObject()
                .put("text", caption.text)
                .put("startMillis", caption.startMillis)
                .put("endMillis", caption.endMillis))
        }
    }.toString()

private fun String.fromCaptionsJson(): List<CaptionWord> = runCatching {
    val array = JSONArray(this)
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val text = item.optString("text")
        if (text.isBlank()) null
        else CaptionWord(text, item.optLong("startMillis"), item.optLong("endMillis"))
    }
}.getOrDefault(emptyList())

private fun List<VisualAsset>.toVisualAssetsJson(): String =
    JSONArray().apply {
        forEach { asset ->
            put(JSONObject()
                .put("localPath", asset.localPath)
                .put("sourcePageUrl", asset.sourcePageUrl)
                .put("licenseName", asset.licenseName)
                .put("attribution", asset.attribution))
        }
    }.toString()

private fun String.fromVisualAssetsJson(): List<VisualAsset> = runCatching {
    val array = JSONArray(this)
    (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val path = item.optString("localPath")
        val page = item.optString("sourcePageUrl")
        val license = item.optString("licenseName")
        if (path.isBlank() || page.isBlank() || license.isBlank()) null
        else VisualAsset(path, page, license, item.optString("attribution"))
    }
}.getOrDefault(emptyList())


class RoomStudioLearningLog(private val dao: StudioLearningDao) : StudioLearningLog {
    override suspend fun append(record: StudioLearningRecord) {
        dao.insert(
            StudioLearningEntity(
                id = record.id,
                jobId = record.jobId,
                channelId = record.channelId,
                topic = record.topic,
                eventType = record.eventType,
                selectedHookIndex = record.selectedHookIndex,
                createdAtEpochMillis = record.createdAtEpochMillis
            )
        )
    }
}

fun createRoomStudioLearningLog(context: Context): RoomStudioLearningLog =
    RoomStudioLearningLog(StudioRoomDatabase.get(context).studioLearningDao())
