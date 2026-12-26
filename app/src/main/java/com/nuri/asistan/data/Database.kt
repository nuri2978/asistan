package com.nuri.asistan.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    @Query("SELECT * FROM PlanItem ORDER BY createdAt DESC")
    fun observeItems(): Flow<List<PlanItem>>

    @Insert suspend fun insert(item: PlanItem): Long
    @Update suspend fun update(item: PlanItem)
    @Delete suspend fun delete(item: PlanItem)

    @Query("SELECT * FROM Purchase ORDER BY date DESC, id DESC")
    fun observePurchases(): Flow<List<Purchase>>

    @Insert suspend fun insertPurchase(p: Purchase): Long

    @Query("DELETE FROM Purchase WHERE itemId = :itemId AND periodKey = :periodKey")
    suspend fun deletePurchases(itemId: Long, periodKey: String)

    @Query("DELETE FROM Purchase WHERE id = :id")
    suspend fun deletePurchase(id: Long)
}

@Database(entities = [PlanItem::class, Purchase::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun plan(): PlanDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            // Eski (yapay zekâ sürümü) veritabanıyla karışmasın diye yeni dosya adı
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "planlayici.db")
                .build().also { instance = it }
        }
    }
}
