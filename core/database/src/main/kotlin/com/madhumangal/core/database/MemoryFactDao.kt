package com.madhumangal.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryFactDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(fact: MemoryFact): Long

    @Update
    suspend fun update(fact: MemoryFact)

    @Query("SELECT * FROM memory_facts WHERE factKey = :factKey ORDER BY updatedAtMs DESC")
    suspend fun getByKey(factKey: String): List<MemoryFact>

    @Query("SELECT * FROM memory_facts WHERE factKey LIKE '%' || :query || '%' OR factValue LIKE '%' || :query || '%' ORDER BY updatedAtMs DESC")
    fun search(query: String): Flow<List<MemoryFact>>

    @Query("SELECT * FROM memory_facts ORDER BY updatedAtMs DESC")
    fun getAllFlow(): Flow<List<MemoryFact>>

    @Query("SELECT * FROM memory_facts WHERE category = :category ORDER BY updatedAtMs DESC")
    fun getByCategory(category: String): Flow<List<MemoryFact>>

    @Query("DELETE FROM memory_facts WHERE id = :id")
    suspend fun deleteById(id: Long)
}
