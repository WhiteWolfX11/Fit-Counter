package com.fitcounter.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface FitDao {
    // --- Produkty
    @Query("SELECT * FROM products ORDER BY name COLLATE NOCASE")
    fun products(): Flow<List<Product>>

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun product(id: Long): Product?

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    suspend fun productByBarcode(barcode: String): Product?

    @Insert
    suspend fun insertProduct(p: Product): Long

    @Update
    suspend fun updateProduct(p: Product)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProduct(id: Long)

    // --- Paczki
    @Query("SELECT * FROM packages ORDER BY openedAt DESC")
    fun packages(): Flow<List<FoodPackage>>

    @Query("SELECT * FROM packages WHERE id = :id")
    suspend fun pkg(id: Long): FoodPackage?

    @Query("SELECT * FROM packages WHERE productId = :productId AND closedAt IS NULL ORDER BY openedAt LIMIT 1")
    suspend fun openPackageFor(productId: Long): FoodPackage?

    @Insert
    suspend fun insertPackage(p: FoodPackage): Long

    @Update
    suspend fun updatePackage(p: FoodPackage)

    @Query("DELETE FROM packages WHERE productId = :productId")
    suspend fun deletePackagesOf(productId: Long)

    // --- Wpisy
    @Query("SELECT * FROM entries ORDER BY timestamp")
    fun entries(): Flow<List<Entry>>

    @Query("SELECT * FROM entries WHERE packageId = :packageId ORDER BY timestamp")
    suspend fun entriesOfPackage(packageId: Long): List<Entry>

    @Insert
    suspend fun insertEntry(e: Entry): Long

    @Update
    suspend fun updateEntry(e: Entry)

    @Delete
    suspend fun deleteEntry(e: Entry)

    @Query("DELETE FROM entries WHERE productId = :productId")
    suspend fun deleteEntriesOf(productId: Long)

    // --- Posiłki
    @Query("SELECT * FROM meals ORDER BY name COLLATE NOCASE")
    fun meals(): Flow<List<Meal>>

    @Query("SELECT * FROM meal_items ORDER BY position")
    fun mealItems(): Flow<List<MealItem>>

    @Insert
    suspend fun insertMeal(m: Meal): Long

    @Update
    suspend fun updateMeal(m: Meal)

    @Query("DELETE FROM meals WHERE id = :id")
    suspend fun deleteMeal(id: Long)

    @Query("DELETE FROM meal_items WHERE mealId = :mealId")
    suspend fun deleteMealItems(mealId: Long)

    @Query("DELETE FROM meal_items WHERE productId = :productId")
    suspend fun deleteMealItemsOfProduct(productId: Long)

    @Insert
    suspend fun insertMealItems(items: List<MealItem>)

    // --- Cele
    @Query("SELECT * FROM goals WHERE id = 1")
    fun goals(): Flow<Goals?>

    @Upsert
    suspend fun saveGoals(g: Goals)
}
