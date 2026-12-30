package com.tronix.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(indices = [Index("checksum"), Index("sourceId"), Index("added")])
data class Sound(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val file: String,
    val art: String?,
    val duration: Long,
    val size: Long,
    val mime: String,
    val bitrate: Int,
    val rate: Int,
    val channels: Int,
    val source: String,
    val url: String?,
    val sourceId: String?,
    val creator: String?,
    val checksum: String,
    val added: Long = System.currentTimeMillis(),
    val liked: Boolean = false,
    val lastPlayed: Long = 0,
    val plays: Int = 0,
    val parentId: String? = null,
    val description: String = "",
    val tags: String = "",
)

@Entity data class Playlist(@PrimaryKey val id: String, val name: String)

@Entity(
    primaryKeys = ["playlist", "sound"],
    indices = [Index("sound")],
    foreignKeys =
        [
            ForeignKey(
                entity = Playlist::class,
                parentColumns = ["id"],
                childColumns = ["playlist"],
                onDelete = ForeignKey.CASCADE,
            ),
            ForeignKey(
                entity = Sound::class,
                parentColumns = ["id"],
                childColumns = ["sound"],
                onDelete = ForeignKey.CASCADE,
            ),
        ],
)
data class Member(
    val playlist: String,
    val sound: String,
    val position: Long = System.currentTimeMillis(),
)

@Entity
data class Attempt(
    @PrimaryKey val id: String,
    val input: String,
    val status: String,
    val at: Long = System.currentTimeMillis(),
    val detail: String = "",
    val soundId: String? = null,
)

@Entity
data class Preset(
    @PrimaryKey val name: String,
    val speed: Float,
    val pitch: Float,
    val bass: Float,
    val gain: Float,
    val reverb: Float,
    val fadeIn: Float,
    val fadeOut: Float,
)

@Dao
interface Library {
    @Query("SELECT * FROM Preset ORDER BY name") fun presets(): Flow<List<Preset>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(preset: Preset)

    @Delete suspend fun remove(preset: Preset)

    @Query("DELETE FROM Sound") suspend fun clearSounds()

    @Query("DELETE FROM Playlist") suspend fun clearPlaylists()

    @Query("DELETE FROM Preset") suspend fun clearPresets()

    @Query("SELECT COUNT(*) FROM Sound WHERE file=:path OR art=:path")
    suspend fun references(path: String): Int

    @Query("SELECT * FROM Sound ORDER BY added DESC") fun sounds(): Flow<List<Sound>>

    @Query("SELECT * FROM Playlist ORDER BY name COLLATE NOCASE")
    fun playlists(): Flow<List<Playlist>>

    @Query("SELECT * FROM Member ORDER BY position") fun members(): Flow<List<Member>>

    @Query("SELECT * FROM Attempt ORDER BY at DESC LIMIT 100") fun history(): Flow<List<Attempt>>

    @Query("DELETE FROM Attempt WHERE status NOT IN ('Queued', 'Importing')")
    suspend fun clearHistory()

    @Query("SELECT * FROM Sound WHERE checksum=:hash LIMIT 1")
    suspend fun identical(hash: String): Sound?

    @Query("SELECT * FROM Sound WHERE sourceId=:source LIMIT 1")
    suspend fun fromSource(source: String): Sound?

    @Query("SELECT * FROM Sound WHERE id=:id") suspend fun get(id: String): Sound?

    @Insert suspend fun add(sound: Sound)

    @Insert suspend fun add(playlist: Playlist)

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun add(member: Member)

    @Query("SELECT MAX(position) FROM Member WHERE playlist = :playlist")
    suspend fun lastPosition(playlist: String): Long?

    @Query("""
        INSERT OR IGNORE INTO Member (playlist, sound, position)
        SELECT Playlist.id, Sound.id, :position FROM Playlist, Sound
        WHERE Playlist.id = :playlist AND Sound.id = :sound
    """)
    suspend fun insertExistingMember(playlist: String, sound: String, position: Long)

    @Transaction
    suspend fun appendToPlaylist(playlist: String, sounds: List<String>) {
        var position = lastPosition(playlist) ?: -1L
        for (sound in sounds.distinct()) {
            insertExistingMember(playlist, sound, ++position)
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun record(attempt: Attempt)

    @Update suspend fun reorder(members: List<Member>)

    @Delete suspend fun remove(member: Member)

    @Delete suspend fun remove(playlist: Playlist)

    @Delete suspend fun remove(sound: Sound)

    @Update suspend fun update(playlist: Playlist)

    @Query(
        "UPDATE Sound SET title=:title, artist=:artist, album=:album, description=:description, tags=:tags WHERE id=:id"
    )
    suspend fun describe(
        id: String,
        title: String,
        artist: String,
        album: String,
        description: String,
        tags: String,
    )

    @Query("UPDATE Sound SET art=:art WHERE id=:id") suspend fun setArtwork(id: String, art: String)

    @Query("UPDATE Sound SET liked=NOT liked WHERE id=:id") suspend fun like(id: String)

    @Query("UPDATE Sound SET plays=plays+1, lastPlayed=:time WHERE id=:id")
    suspend fun played(id: String, time: Long)

    @Query(
        "UPDATE Attempt SET status='Interrupted', detail='Retry the import. For a shared file, select it again if access has expired.' WHERE status='Queued' OR status='Importing'"
    )
    suspend fun recover()
}

@androidx.room.Database(
    entities = [Sound::class, Playlist::class, Member::class, Attempt::class, Preset::class],
    version = 2,
)
abstract class Database : RoomDatabase() {
    abstract fun library(): Library
}
