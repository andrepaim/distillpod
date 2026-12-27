package dev.distillpod.android.data

import dev.distillpod.android.sync.SyncArtifactEntity
import dev.distillpod.android.sync.SyncPreferenceEntity
import dev.distillpod.android.sync.SyncViewEntity
import dev.distillpod.android.sync.SyncPublicFeedEntity
import dev.distillpod.android.sync.SyncBindingEntity
import dev.distillpod.android.sync.SyncRemoteEntity
import dev.distillpod.android.sync.SyncDao
import dev.distillpod.android.sync.SyncOutboxEntity
import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "podcasts", indices = [Index(value = ["feedUrl"], unique = true)])
data class PodcastEntity(
    @PrimaryKey val id: String, val feedUrl: String, val title: String,
    val author: String = "", val description: String = "", val imageUrl: String? = null,
    val subscribed: Boolean = true, val etag: String? = null, val lastModified: String? = null,
    val refreshedAt: Long = 0, val error: String? = null,
    val originalFeedUrl: String = "",
    val websiteUrl: String? = null,
)

@Entity(tableName = "episodes", foreignKeys = [ForeignKey(entity = PodcastEntity::class, parentColumns = ["id"], childColumns = ["podcastId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("podcastId"), Index(value = ["podcastId", "guid"], unique = true), Index("publishedAt")])
data class EpisodeEntity(
    @PrimaryKey val id: String, val podcastId: String, val guid: String, val title: String, val audioUrl: String,
    val description: String = "", val imageUrl: String? = null, val publishedAt: Long = 0, val durationMs: Long = 0,
    val mimeType: String? = null, val transcriptUrl: String? = null, val transcriptType: String? = null,
    val positionMs: Long = 0, val completed: Boolean = false, val lastPlayedAt: Long = 0,
    val localFile: String? = null, val downloadState: String = "none", val downloadedBytes: Long = 0,
    val totalBytes: Long = 0, val etag: String? = null, val lastModified: String? = null,
    val mediaFingerprint: String = "", val error: String? = null,
    val webpageUrl: String? = null,
    val sourceOrder: Int? = null,
    @ColumnInfo(defaultValue = "0") val localDownloadedAt: Long = 0,
)

@Entity(tableName = "queue", foreignKeys = [ForeignKey(entity = EpisodeEntity::class, parentColumns = ["id"], childColumns = ["episodeId"], onDelete = ForeignKey.CASCADE)], indices = [Index("sortOrder")])
data class QueueEntryEntity(@PrimaryKey val episodeId: String, val sortOrder: Int)

/** Episode columns that decide reviewed ad skipping for a downloaded file. */
data class AdSourceRow(val id: String, val podcastId: String, val localFile: String?, val mediaFingerprint: String, val durationMs: Long)
/** Episode columns shown by media browsers; lastPlayedAt is compared at minute resolution. */
data class BrowseRow(val id: String, val title: String, val completed: Boolean, val localFile: String?, val downloadState: String, val lastPlayedAt: Long)

@Entity(tableName = "player_session")
data class PlayerSessionEntity(@PrimaryKey val id: Int = 0, val episodeId: String?, val speed: Float = 1f)

@Entity(tableName = "transcripts", foreignKeys = [ForeignKey(entity = EpisodeEntity::class, parentColumns = ["id"], childColumns = ["episodeId"], onDelete = ForeignKey.CASCADE)])
data class TranscriptEntity(
    @PrimaryKey val episodeId: String, val revision: String, val fingerprint: String, val model: String,
    val language: String, val source: String = "whisper", val state: String = "queued",
    val durationMs: Long = 0, val processedMs: Long = 0, val error: String? = null,
    @ColumnInfo(defaultValue = "0") val lookupOnline: Boolean = false,
    @ColumnInfo(defaultValue = "0") val replaceOnline: Boolean = false,
    @ColumnInfo(defaultValue = "0") val localCreatedAt: Long = 0,
)

/**
 * The transcript an explicit local re-transcription replaces (#229). Its segments and coverage stay
 * under their own revision, readable and searchable while the replacement is prepared, and are removed
 * once the replacement is ready. Local working state only: never backed up or synced.
 */
@Entity(tableName = "previous_transcripts", foreignKeys = [ForeignKey(entity = EpisodeEntity::class, parentColumns = ["id"], childColumns = ["episodeId"], onDelete = ForeignKey.CASCADE)])
data class PreviousTranscriptEntity(
    @PrimaryKey val episodeId: String, val revision: String, val fingerprint: String, val model: String,
    val language: String, val source: String, val state: String, val durationMs: Long, val processedMs: Long,
) {
    fun transcript() = TranscriptEntity(episodeId, revision, fingerprint, model, language, source, state, durationMs, processedMs)
    /** Only text for the episode's current audio is readable. */
    fun matches(ep: EpisodeEntity) = fingerprint == ep.mediaFingerprint
    companion object {
        fun of(row: TranscriptEntity) = PreviousTranscriptEntity(row.episodeId, row.revision, row.fingerprint, row.model,
            row.language, row.source, row.state, row.durationMs, row.processedMs)
    }
}

@Entity(tableName = "segments", primaryKeys = ["episodeId", "revision", "startMs", "ordinal"],
    foreignKeys = [ForeignKey(entity = EpisodeEntity::class, parentColumns = ["id"], childColumns = ["episodeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["episodeId", "revision", "endMs"])])
data class SegmentEntity(val episodeId: String, val revision: String, val startMs: Long, val endMs: Long, val text: String, val ordinal: Int = 0)

@Entity(tableName = "transcript_coverage", primaryKeys = ["episodeId", "revision", "startMs"],
    foreignKeys = [ForeignKey(entity = EpisodeEntity::class, parentColumns = ["id"], childColumns = ["episodeId"], onDelete = ForeignKey.CASCADE)])
data class CoverageEntity(val episodeId: String, val revision: String, val startMs: Long, val endMs: Long)

@Entity(tableName = "distillations", foreignKeys = [ForeignKey(entity = EpisodeEntity::class, parentColumns = ["id"], childColumns = ["episodeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("episodeId"), Index("createdAt"), Index("state")])
data class DistillationEntity(
    @PrimaryKey val id: String, val episodeId: String, val startMs: Long, val endMs: Long,
    val excerpt: String = "", val quote: String? = null, val insight: String? = null,
    val revision: String = "", val fingerprint: String = "", val state: String = "waiting_transcript",
    val createdAt: Long = System.currentTimeMillis(), val error: String? = null, val model: String? = null,
    @ColumnInfo(defaultValue = "''") val attempt: String = "",
    @ColumnInfo(defaultValue = "''") val sourceJson: String = "",
)

@Entity(tableName = "models")
data class ModelEntity(@PrimaryKey val id: String, val state: String = "missing", val bytes: Long = 0, val etag: String? = null, val error: String? = null)

@Entity(tableName = "analyses", foreignKeys = [ForeignKey(entity = EpisodeEntity::class, parentColumns = ["id"], childColumns = ["episodeId"], onDelete = ForeignKey.CASCADE)])
data class AnalysisEntity(@PrimaryKey val episodeId: String, val revision: String, val state: String = "queued", val summary: String = "", val chaptersJson: String = "[]", val adsJson: String = "[]", val completedParts: Int = 0, val totalParts: Int = 0, val error: String? = null,
    val model: String? = null, @ColumnInfo(defaultValue = "1") val promptVersion: Int = 1, @ColumnInfo(defaultValue = "''") val attempt: String = "")

@Entity(tableName = "analysis_parts", primaryKeys = ["episodeId", "revision", "part"],
    foreignKeys = [ForeignKey(entity = EpisodeEntity::class, parentColumns = ["id"], childColumns = ["episodeId"], onDelete = ForeignKey.CASCADE)])
data class AnalysisPartEntity(val episodeId: String, val revision: String, val part: Int, val json: String)

@Entity(tableName = "messages", foreignKeys = [ForeignKey(entity = EpisodeEntity::class, parentColumns = ["id"], childColumns = ["episodeId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["episodeId", "createdAt"])])
data class MessageEntity(@PrimaryKey val id: String, val episodeId: String, val role: String, val text: String, val state: String = "succeeded", val createdAt: Long = System.currentTimeMillis(), val replyTo: String? = null, val error: String? = null,
    @ColumnInfo(defaultValue = "'[]'") val sourcesJson: String = "[]", @ColumnInfo(defaultValue = "''") val revision: String = "",
    @ColumnInfo(defaultValue = "''") val fingerprint: String = "", val model: String? = null, @ColumnInfo(defaultValue = "''") val attempt: String = "")

@Entity(tableName = "research", foreignKeys = [ForeignKey(entity = DistillationEntity::class, parentColumns = ["id"], childColumns = ["distillationId"], onDelete = ForeignKey.CASCADE)], indices = [Index("distillationId")])
data class ResearchEntity(@PrimaryKey val id: String, val distillationId: String, val state: String = "queued", val report: String = "", val sourcesJson: String = "[]", val mode: String = "transcript", val createdAt: Long = System.currentTimeMillis(), val error: String? = null)

@Entity(tableName = "suggestions")
data class SuggestionEntity(@PrimaryKey val feedUrl: String, val title: String, val author: String = "", val imageUrl: String? = null, val reason: String, val dismissed: Boolean = false, val createdAt: Long = System.currentTimeMillis())

@Dao
interface LibraryDao {
    @Query("SELECT * FROM online_transcripts") fun observeOnlineTranscripts(): Flow<List<OnlineTranscriptEntity>>
    @Query("SELECT * FROM online_transcripts WHERE episodeId=:id") suspend fun onlineTranscript(id: String): OnlineTranscriptEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putOnlineTranscript(value: OnlineTranscriptEntity)
    @Query("UPDATE online_transcripts SET selected=0 WHERE episodeId=:id") suspend fun deselectOnline(id: String)
    @Query("SELECT * FROM transcript_lookup WHERE episodeId=:id") suspend fun transcriptLookup(id: String): TranscriptLookupEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTranscriptLookup(value: TranscriptLookupEntity)

    @Query("SELECT * FROM post_drafts ORDER BY updatedAt DESC") fun observePosts(): Flow<List<PostDraftEntity>>
    @Query("SELECT * FROM post_drafts WHERE id=:id") suspend fun post(id: String): PostDraftEntity?
    @Upsert suspend fun putPost(value: PostDraftEntity)
    @Query("DELETE FROM post_drafts WHERE id=:id") suspend fun deletePost(id: String)

    @Query("SELECT * FROM podcasts ORDER BY title COLLATE NOCASE") fun observePodcasts(): Flow<List<PodcastEntity>>
    @Query("SELECT * FROM podcasts ORDER BY title COLLATE NOCASE") suspend fun podcasts(): List<PodcastEntity>
    @Query("SELECT EXISTS(SELECT 1 FROM podcasts WHERE subscribed = 1)") suspend fun hasFollowedShows(): Boolean
    @Query("SELECT * FROM podcasts WHERE id=:id") suspend fun podcast(id: String): PodcastEntity?
    @Query("SELECT * FROM podcasts WHERE feedUrl=:url OR originalFeedUrl=:url LIMIT 1") suspend fun podcastByUrl(url: String): PodcastEntity?
    @Upsert suspend fun putPodcast(value: PodcastEntity)
    /** Refresh bookkeeping only (#226): never rewrite the subscription or metadata from a row read before the request. */
    @Query("UPDATE podcasts SET refreshedAt=:at, error=NULL WHERE id=:id") suspend fun markPodcastRefreshed(id: String, at: Long)
    /** The next refresh of every feed downloads it in full; listening, download and subscription state are untouched. */
    @Query("UPDATE podcasts SET etag=NULL, lastModified=NULL") suspend fun forgetFeedValidators()
    @Query("UPDATE podcasts SET error=:error WHERE id=:id") suspend fun setPodcastError(id: String, error: String)
    @Query("DELETE FROM podcasts WHERE id=:id") suspend fun deletePodcast(id: String)
    @Query("SELECT * FROM episodes ORDER BY publishedAt DESC, COALESCE(sourceOrder, 2147483647), title, id") fun observeEpisodes(): Flow<List<EpisodeEntity>>
    @Query("SELECT * FROM episodes ORDER BY publishedAt DESC, COALESCE(sourceOrder, 2147483647), title, id") suspend fun episodes(): List<EpisodeEntity>
    @Query("SELECT EXISTS(SELECT 1 FROM episodes)") suspend fun hasEpisodes(): Boolean
    @Query("SELECT * FROM episodes WHERE podcastId=:id ORDER BY COALESCE(sourceOrder, 2147483647), publishedAt DESC, title, id") suspend fun episodesForPodcast(id: String): List<EpisodeEntity>
    @Query("SELECT e.* FROM episodes e INNER JOIN podcasts p ON p.id=e.podcastId WHERE p.subscribed=1 AND e.completed=0 ORDER BY e.publishedAt DESC, COALESCE(e.sourceOrder, 2147483647), e.id LIMIT 1")
    suspend fun autoNewestUnfinished(): EpisodeEntity?
    @Query("SELECT e.* FROM episodes e INNER JOIN podcasts p ON p.id=e.podcastId WHERE p.subscribed=1 ORDER BY e.publishedAt DESC, COALESCE(e.sourceOrder, 2147483647), e.id LIMIT :limit OFFSET :offset")
    suspend fun autoSearchCandidates(limit: Int, offset: Long): List<EpisodeEntity>
    @Query("SELECT * FROM podcasts WHERE subscribed=1 ORDER BY title COLLATE NOCASE, id LIMIT :limit OFFSET :offset")
    suspend fun autoPodcasts(limit: Int, offset: Long): List<PodcastEntity>
    @Query("""SELECT e.* FROM episodes e LEFT JOIN queue q ON q.episodeId=e.id
        WHERE (:section='continue' AND e.completed=0 AND e.positionMs>0)
           OR (:section='queue' AND q.episodeId IS NOT NULL)
           OR (:section='downloads' AND e.localFile IS NOT NULL AND e.downloadState='downloaded')
           OR (:section='show' AND e.podcastId=:show)
        ORDER BY CASE WHEN :section='continue' AND e.id=:current THEN 0 ELSE 1 END,
          CASE WHEN :section='queue' THEN q.sortOrder END,
          CASE WHEN :section='continue' THEN e.lastPlayedAt END DESC,
          CASE WHEN :section='show' THEN e.sourceOrder END,
          e.publishedAt DESC, COALESCE(e.sourceOrder, 2147483647), e.id
        LIMIT :limit OFFSET :offset""")
    suspend fun autoEpisodes(section: String, show: String, current: String?, limit: Int, offset: Long): List<EpisodeEntity>
    @Query("SELECT * FROM episodes WHERE id=:id") suspend fun episode(id: String): EpisodeEntity?
    /** Narrow playback observers (#141): progress columns are excluded so their writes do not re-emit. */
    @Query("SELECT localFile FROM episodes WHERE id=:id") fun observeEpisodeLocalFile(id: String): Flow<String?>
    @Query("SELECT id, podcastId, localFile, mediaFingerprint, durationMs FROM episodes WHERE localFile IS NOT NULL AND id IN (SELECT episodeId FROM analyses WHERE state='succeeded') ORDER BY id")
    fun observeAdSources(): Flow<List<AdSourceRow>>
    @Query("SELECT id, title, completed, localFile, downloadState, lastPlayedAt FROM episodes ORDER BY id") fun observeBrowseRows(): Flow<List<BrowseRow>>
    @Upsert suspend fun putEpisode(value: EpisodeEntity)
    @Upsert suspend fun putEpisodes(values: List<EpisodeEntity>)
    @Query("UPDATE episodes SET positionMs=:position, durationMs=CASE WHEN :duration>0 THEN :duration ELSE durationMs END, completed=CASE WHEN :complete THEN 1 ELSE completed END, lastPlayedAt=:at WHERE id=:id")
    suspend fun progress(id: String, position: Long, duration: Long, complete: Boolean, at: Long)
    @Query("UPDATE episodes SET completed=:complete WHERE id=:id") suspend fun markCompleted(id: String, complete: Boolean)
    @Query("UPDATE episodes SET positionMs=0, completed=0, lastPlayedAt=0 WHERE podcastId=:id")
    suspend fun resetShowListening(id: String)
    /** Fill source metadata that is still missing; never replace known values or touch listening state. */
    @Query("UPDATE episodes SET publishedAt=CASE WHEN publishedAt<=0 AND :publishedAt>0 THEN :publishedAt ELSE publishedAt END, description=CASE WHEN description='' THEN :description ELSE description END WHERE id=:id")
    suspend fun fillMissingEpisodeMetadata(id: String, publishedAt: Long, description: String)
    @Query("UPDATE episodes SET downloadState=:state, downloadedBytes=:bytes, totalBytes=:total, etag=:etag, lastModified=:modified, error=:error WHERE id=:id")
    suspend fun downloadProgress(id: String, state: String, bytes: Long, total: Long, etag: String?, modified: String?, error: String?)
    /** Conditional so a late worker update cannot rewrite a pause, resume or completed download. */
    @Query("UPDATE episodes SET downloadState=:to, error=:error WHERE id=:id AND downloadState IN (:from)")
    suspend fun transitionDownload(id: String, from: List<String>, to: String, error: String?): Int
    @Query("UPDATE episodes SET localDownloadedAt=CASE WHEN localFile=:file THEN localDownloadedAt ELSE MAX(0,:completedAt) END, localFile=:file, mediaFingerprint=:fingerprint, downloadState='downloaded', downloadedBytes=:bytes, totalBytes=:bytes, error=NULL WHERE id=:id")
    suspend fun downloadComplete(id: String, file: String, fingerprint: String, bytes: Long, completedAt: Long = System.currentTimeMillis())
    @Query("UPDATE episodes SET localFile=NULL, localDownloadedAt=0, downloadState='none', downloadedBytes=0, error=NULL WHERE id=:id") suspend fun removeDownload(id: String)
    @Query("SELECT * FROM queue ORDER BY sortOrder") suspend fun queue(): List<QueueEntryEntity>
    @Query("SELECT * FROM queue ORDER BY sortOrder") fun observeQueue(): Flow<List<QueueEntryEntity>>
    @Query("DELETE FROM queue") suspend fun clearQueue()
    @Insert suspend fun insertQueue(entries: List<QueueEntryEntity>)
    @Query("SELECT * FROM player_session WHERE id=0") suspend fun playerSession(): PlayerSessionEntity?
    @Upsert suspend fun putPlayerSession(value: PlayerSessionEntity)
    @Query("SELECT * FROM transcripts") fun observeTranscripts(): Flow<List<TranscriptEntity>>
    @Query("SELECT * FROM transcripts") suspend fun transcripts(): List<TranscriptEntity>
    @Query("UPDATE episodes SET durationMs=:duration WHERE id=:id") suspend fun duration(id: String, duration: Long)
    @Query("SELECT * FROM transcripts WHERE episodeId=:id") suspend fun transcript(id: String): TranscriptEntity?
    /** Local age belongs to a revision, never to progress or a portable object's timestamp. */
    @Transaction
    suspend fun putTranscript(value: TranscriptEntity, createdAt: Long = System.currentTimeMillis()) {
        val old = transcript(value.episodeId)
        writeTranscript(value.copy(localCreatedAt = if (old?.revision == value.revision) old.localCreatedAt else createdAt.coerceAtLeast(0)))
    }
    // Room primitive; all application writes use the transactional entry point above.
    @Upsert suspend fun writeTranscript(value: TranscriptEntity)
    @Query("UPDATE transcripts SET state='processing', error=NULL WHERE episodeId=:id AND revision=:revision AND state IN ('queued','processing')")
    suspend fun beginTranscriptProcessing(id: String, revision: String): Int
    /** A late state transition must neither recreate work nor restore a stale checkpoint. */
    @Query("UPDATE transcripts SET state=:state, error=:error WHERE episodeId=:id AND revision=:revision AND state IN (:fromStates)")
    suspend fun transitionTranscriptState(id: String, revision: String, fromStates: List<String>, state: String, error: String?): Int
    @Query("SELECT * FROM segments WHERE episodeId=:id AND revision=:revision ORDER BY startMs,ordinal") suspend fun segments(id: String, revision: String): List<SegmentEntity>
    @Query("SELECT * FROM segments WHERE episodeId=:id AND revision=:revision AND endMs>:start AND startMs<:end ORDER BY startMs,ordinal") suspend fun window(id: String, revision: String, start: Long, end: Long): List<SegmentEntity>
    /** Every application segment write: finished-content capture must rebuild an episode whose rows were written. */
    @Transaction suspend fun putSegments(values: List<SegmentEntity>) {
        writeSegments(values)
        forgetArtifactSources(values.map { "__artifact_source_${it.episodeId}" }.distinct())
    }
    // Room primitive; application writes use the transactional entry point above.
    @Upsert suspend fun writeSegments(values: List<SegmentEntity>)
    @Query("DELETE FROM sync_views WHERE entityKey IN (:keys)") suspend fun forgetArtifactSources(keys: List<String>)
    @Query("SELECT * FROM transcript_coverage WHERE episodeId=:id AND revision=:revision ORDER BY startMs") suspend fun coverage(id: String, revision: String): List<CoverageEntity>
    @Upsert suspend fun putCoverage(value: CoverageEntity)
    @Query("DELETE FROM segments WHERE episodeId=:id") suspend fun deleteSegments(id: String)
    @Query("DELETE FROM transcript_coverage WHERE episodeId=:id") suspend fun deleteCoverage(id: String)
    @Query("DELETE FROM segments WHERE episodeId=:id AND revision<>:keep") suspend fun deleteSegmentsExcept(id: String, keep: String)
    @Query("DELETE FROM transcript_coverage WHERE episodeId=:id AND revision<>:keep") suspend fun deleteCoverageExcept(id: String, keep: String)
    @Query("SELECT * FROM previous_transcripts") fun observePreviousTranscripts(): Flow<List<PreviousTranscriptEntity>>
    @Query("SELECT * FROM previous_transcripts WHERE episodeId=:id") suspend fun previousTranscript(id: String): PreviousTranscriptEntity?
    @Upsert suspend fun putPreviousTranscript(value: PreviousTranscriptEntity)
    @Query("DELETE FROM previous_transcripts WHERE episodeId=:id") suspend fun deletePreviousTranscript(id: String)
    /** Removes every revision's text, including a transcript kept readable during a replacement. */
    @Transaction suspend fun deleteTranscriptText(id: String) { deleteSegments(id); deleteCoverage(id); deletePreviousTranscript(id) }
    @Query("SELECT * FROM distillations ORDER BY createdAt DESC") fun observeDistillations(): Flow<List<DistillationEntity>>
    @Query("SELECT * FROM distillations ORDER BY createdAt DESC") suspend fun distillations(): List<DistillationEntity>
    @Query("SELECT EXISTS(SELECT 1 FROM distillations)") suspend fun hasSavedMoments(): Boolean
    @Query("SELECT * FROM distillations WHERE id=:id") suspend fun distillation(id: String): DistillationEntity?
    @Query("SELECT * FROM distillations WHERE episodeId=:id AND createdAt>:after AND ABS(endMs-:position)<1000 ORDER BY createdAt DESC LIMIT 1") suspend fun recentCapture(id: String, position: Long, after: Long): DistillationEntity?
    @Upsert suspend fun putDistillation(value: DistillationEntity)
    @Upsert suspend fun putMomentAttempt(value: MomentAttemptEntity)
    @Query("SELECT * FROM moment_attempts WHERE id=:id") suspend fun momentAttempt(id: String): MomentAttemptEntity?
    @Query("SELECT * FROM moment_attempts WHERE id=:id") fun observeMomentAttempt(id: String): Flow<MomentAttemptEntity?>
    @Query("SELECT * FROM moment_attempts WHERE momentId=:id ORDER BY createdAt DESC") suspend fun momentAttempts(id: String): List<MomentAttemptEntity>
    @Upsert suspend fun putMomentVersion(value: MomentVersionEntity)
    @Query("SELECT * FROM moment_versions WHERE momentId=:id ORDER BY createdAt DESC") suspend fun momentVersions(id: String): List<MomentVersionEntity>
    @Query("SELECT * FROM moment_versions WHERE momentId=:id ORDER BY createdAt DESC") fun observeMomentVersions(id: String): Flow<List<MomentVersionEntity>>
    @Query("DELETE FROM distillations WHERE id=:id") suspend fun deleteDistillation(id: String)
    @Query("SELECT * FROM models") fun observeModels(): Flow<List<ModelEntity>>
    @Query("SELECT * FROM models WHERE id=:id") suspend fun model(id: String): ModelEntity?
    @Upsert suspend fun putModel(value: ModelEntity)
    @Query("UPDATE models SET state=:to, error=:error WHERE id=:id AND state IN (:from)")
    suspend fun transitionModel(id: String, from: List<String>, to: String, error: String?): Int
    @Query("SELECT * FROM analyses") fun observeAnalyses(): Flow<List<AnalysisEntity>>
    @Query("SELECT * FROM analyses") suspend fun analyses(): List<AnalysisEntity>
    @Query("SELECT * FROM analyses WHERE episodeId=:id") suspend fun analysis(id: String): AnalysisEntity?
    @Upsert suspend fun putAnalysis(value: AnalysisEntity)
    /** Conditional so a pause that lands as the work finishes cannot hide the completed result. */
    @Query("UPDATE analyses SET state='failed', error=:error WHERE episodeId=:id AND state IN ('queued','running')")
    suspend fun pauseAnalysis(id: String, error: String): Int
    @Query("SELECT * FROM analysis_parts WHERE episodeId=:id AND revision=:revision ORDER BY part") suspend fun analysisParts(id: String, revision: String): List<AnalysisPartEntity>
    @Upsert suspend fun putAnalysisPart(value: AnalysisPartEntity)
    @Query("DELETE FROM analysis_parts WHERE episodeId=:id") suspend fun deleteAnalysisParts(id: String)
    @Query("SELECT * FROM messages ORDER BY createdAt,id") fun observeMessages(): Flow<List<MessageEntity>>
    @Query("SELECT * FROM messages ORDER BY createdAt,id") suspend fun messages(): List<MessageEntity>
    @Query("SELECT * FROM messages WHERE id=:id") suspend fun message(id: String): MessageEntity?
    @Upsert suspend fun putMessage(value: MessageEntity)
    @Query("UPDATE messages SET fingerprint=:to WHERE episodeId=:id AND fingerprint=:from")
    suspend fun retagMessages(id: String, from: String, to: String)
    @Query("UPDATE messages SET state='failed', error=:error WHERE id=:id AND role='assistant' AND state IN ('queued','running')")
    suspend fun pauseReply(id: String, error: String): Int
    @Query("SELECT * FROM research ORDER BY createdAt DESC") fun observeResearch(): Flow<List<ResearchEntity>>
    @Query("SELECT * FROM research ORDER BY createdAt DESC") suspend fun researches(): List<ResearchEntity>
    @Query("SELECT * FROM research WHERE id=:id") suspend fun research(id: String): ResearchEntity?
    @Upsert suspend fun putResearch(value: ResearchEntity)
    @Query("UPDATE research SET state='failed', error=:error WHERE id=:id AND state IN ('queued','running')")
    suspend fun pauseResearch(id: String, error: String): Int
    @Query("SELECT * FROM suggestions ORDER BY createdAt DESC") fun observeSuggestions(): Flow<List<SuggestionEntity>>
    @Query("SELECT * FROM suggestions ORDER BY createdAt DESC") suspend fun suggestions(): List<SuggestionEntity>
    @Upsert suspend fun putSuggestions(values: List<SuggestionEntity>)
    @Query("UPDATE suggestions SET dismissed=1 WHERE feedUrl=:url") suspend fun dismissSuggestion(url: String)
}

@Database(entities = [ShowAutomationEntity::class, EpisodeAutomationEntity::class, EpisodeAdPreferenceEntity::class, MomentAttemptEntity::class, MomentVersionEntity::class, OnlineTranscriptEntity::class, TranscriptLookupEntity::class, PostDraftEntity::class, PodcastEntity::class, EpisodeEntity::class, QueueEntryEntity::class, PlayerSessionEntity::class,
    TranscriptEntity::class, PreviousTranscriptEntity::class, SegmentEntity::class, CoverageEntity::class, DistillationEntity::class, ModelEntity::class,
    AnalysisEntity::class, AnalysisPartEntity::class, MessageEntity::class, ResearchEntity::class, SuggestionEntity::class, SyncOutboxEntity::class, SyncBindingEntity::class, SyncRemoteEntity::class, SyncPublicFeedEntity::class, SyncViewEntity::class, SyncPreferenceEntity::class, SyncArtifactEntity::class], version = 13, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun automation(): AutomationDao
    abstract fun library(): LibraryDao
    abstract fun sync(): SyncDao
    companion object {
        /** Additive: a transcript kept readable while an explicit local replacement is prepared (#229). */
        val MIGRATION_12_13 = object : androidx.room.migration.Migration(12, 13) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `previous_transcripts` (`episodeId` TEXT NOT NULL, `revision` TEXT NOT NULL, `fingerprint` TEXT NOT NULL, `model` TEXT NOT NULL, `language` TEXT NOT NULL, `source` TEXT NOT NULL, `state` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `processedMs` INTEGER NOT NULL, PRIMARY KEY(`episodeId`), FOREIGN KEY(`episodeId`) REFERENCES `episodes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            }
        }
        val MIGRATION_11_12 = object : androidx.room.migration.Migration(11, 12) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN localDownloadedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transcripts ADD COLUMN localCreatedAt INTEGER NOT NULL DEFAULT 0")
            }
        }
        val MIGRATION_10_11 = object : androidx.room.migration.Migration(10, 11) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episodes ADD COLUMN sourceOrder INTEGER")
            }
        }
        val MIGRATION_9_10 = object : androidx.room.migration.Migration(9, 10) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS show_automation (podcastId TEXT NOT NULL PRIMARY KEY, enabledAt INTEGER NOT NULL, initialized INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS episode_automation (episodeId TEXT NOT NULL PRIMARY KEY, podcastId TEXT NOT NULL, stage TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS episode_ad_preferences (episodeId TEXT NOT NULL PRIMARY KEY, revision TEXT NOT NULL, enabled INTEGER NOT NULL)")
            }
        }
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE analyses ADD COLUMN model TEXT")
                db.execSQL("ALTER TABLE analyses ADD COLUMN promptVersion INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE analyses ADD COLUMN attempt TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE distillations ADD COLUMN attempt TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE messages ADD COLUMN sourcesJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE messages ADD COLUMN revision TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE messages ADD COLUMN fingerprint TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE messages ADD COLUMN model TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN attempt TEXT NOT NULL DEFAULT ''")
            }
        }
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_outbox (operationId TEXT NOT NULL, uid TEXT NOT NULL, generation TEXT NOT NULL, entityKey TEXT NOT NULL, baseVersion INTEGER NOT NULL, payload TEXT NOT NULL, deleted INTEGER NOT NULL, PRIMARY KEY(operationId))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sync_outbox_uid_generation ON sync_outbox (uid,generation)")
            }
        }
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sync_outbox ADD COLUMN state TEXT NOT NULL DEFAULT 'queued'")
                db.execSQL("ALTER TABLE sync_outbox ADD COLUMN baseline INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_binding (id INTEGER NOT NULL, uid TEXT NOT NULL, generation TEXT NOT NULL, enabled INTEGER NOT NULL, lease TEXT NOT NULL, bootstrapped INTEGER NOT NULL, bootstrapAfter TEXT NOT NULL, bootstrapHead INTEGER NOT NULL, cursor INTEGER NOT NULL, status TEXT NOT NULL, lastSyncedAt INTEGER NOT NULL, PRIMARY KEY(id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_remote (uid TEXT NOT NULL, generation TEXT NOT NULL, entityKey TEXT NOT NULL, version INTEGER NOT NULL, payload TEXT NOT NULL, deleted INTEGER NOT NULL, sequence INTEGER NOT NULL, PRIMARY KEY(uid,generation,entityKey))")
            }
        }
        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_public_feeds (podcastId TEXT NOT NULL, PRIMARY KEY(podcastId))")
            }
        }
        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_views (entityKey TEXT NOT NULL, version INTEGER NOT NULL, sessionId TEXT NOT NULL, sequence INTEGER NOT NULL, checkpointAt INTEGER NOT NULL, active INTEGER NOT NULL, completionBase INTEGER NOT NULL, PRIMARY KEY(entityKey))")
                db.execSQL("INSERT INTO sync_views (entityKey,version,sessionId,sequence,checkpointAt,active,completionBase) SELECT entityKey,version,'',0,0,0,0 FROM sync_remote WHERE uid=(SELECT uid FROM sync_binding WHERE id=0) AND generation=(SELECT generation FROM sync_binding WHERE id=0)")
            }
        }
        val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_artifacts (uid TEXT NOT NULL, generation TEXT NOT NULL, hash TEXT NOT NULL, expandedBytes INTEGER NOT NULL, state TEXT NOT NULL, localFile TEXT NOT NULL, episodeId TEXT NOT NULL, revision TEXT NOT NULL, PRIMARY KEY(uid,generation,hash))")
                db.execSQL("CREATE TABLE IF NOT EXISTS sync_preferences (name TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY(name))")
            }
        }
        val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE podcasts ADD COLUMN websiteUrl TEXT")
                db.execSQL("ALTER TABLE episodes ADD COLUMN webpageUrl TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS post_drafts (id TEXT NOT NULL, sourceMomentId TEXT, content TEXT NOT NULL, revision INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id), FOREIGN KEY(sourceMomentId) REFERENCES distillations(id) ON UPDATE NO ACTION ON DELETE SET NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_post_drafts_sourceMomentId ON post_drafts(sourceMomentId)")
                db.execSQL("ALTER TABLE transcripts ADD COLUMN lookupOnline INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transcripts ADD COLUMN replaceOnline INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS online_transcripts (episodeId TEXT NOT NULL, revision TEXT NOT NULL, audioUrl TEXT NOT NULL, providerId TEXT NOT NULL, retrievedAt INTEGER NOT NULL, createdAt TEXT NOT NULL, durationMs INTEGER NOT NULL, language TEXT NOT NULL, segmentsJson TEXT NOT NULL, contentHash TEXT NOT NULL, selected INTEGER NOT NULL, PRIMARY KEY(episodeId), FOREIGN KEY(episodeId) REFERENCES episodes(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE TABLE IF NOT EXISTS transcript_lookup (episodeId TEXT NOT NULL, identity TEXT NOT NULL, retryAt INTEGER NOT NULL, PRIMARY KEY(episodeId), FOREIGN KEY(episodeId) REFERENCES episodes(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            }
        }
        val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE distillations ADD COLUMN sourceJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE TABLE IF NOT EXISTS moment_attempts (id TEXT NOT NULL, momentId TEXT NOT NULL, contextJson TEXT NOT NULL, candidateJson TEXT NOT NULL, reviewJson TEXT NOT NULL, model TEXT NOT NULL, reviewModel TEXT NOT NULL, state TEXT NOT NULL, createdAt INTEGER NOT NULL, generationMs INTEGER NOT NULL, reviewMs INTEGER NOT NULL, generationCalls INTEGER NOT NULL, reviewCalls INTEGER NOT NULL, run TEXT NOT NULL, PRIMARY KEY(id), FOREIGN KEY(momentId) REFERENCES distillations(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_moment_attempts_momentId ON moment_attempts(momentId)")
                db.execSQL("CREATE TABLE IF NOT EXISTS moment_versions (id TEXT NOT NULL, momentId TEXT NOT NULL, snapshot TEXT NOT NULL, createdAt INTEGER NOT NULL, PRIMARY KEY(id), FOREIGN KEY(momentId) REFERENCES distillations(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_moment_versions_momentId ON moment_versions(momentId)")
            }
        }
        fun open(context: Context): AppDatabase = Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "library.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13).build()
    }
}
