package com.localcodebox.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "scan_history", indices = [Index(value = ["content", "timestamp"])])
data class ScanRecord(@PrimaryKey(autoGenerate = true) val id: Long = 0, val timestamp: Long, val format: String, val content: String, val type: String, val isFavorite: Boolean = false, val rawPayload: String)
@Dao interface HistoryDao {
    @Insert suspend fun insert(record: ScanRecord): Long
    @Query("DELETE FROM scan_history WHERE id = :id") suspend fun deleteById(id: Long)
    @Query("DELETE FROM scan_history") suspend fun clearAll()
    @Query("UPDATE scan_history SET isFavorite = NOT isFavorite WHERE id = :id") suspend fun toggleFavorite(id: Long)
    @Query("SELECT * FROM scan_history WHERE content LIKE '%' || :query || '%' ORDER BY timestamp DESC") fun search(query: String): Flow<List<ScanRecord>>
    @Query("SELECT * FROM scan_history WHERE (:format = '' OR format = :format) ORDER BY timestamp DESC") fun filterByFormat(format: String): Flow<List<ScanRecord>>
    @Query("SELECT * FROM scan_history ORDER BY timestamp DESC") fun all(): Flow<List<ScanRecord>>
}
@Database(entities = [ScanRecord::class], version = 1, exportSchema = false)
abstract class LocalDatabase : RoomDatabase() { abstract fun historyDao(): HistoryDao }
