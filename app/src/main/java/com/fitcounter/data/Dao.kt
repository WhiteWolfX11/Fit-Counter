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

    /** Paczka do której liczy się jedzenie: najpierw otwarta, potem nieotwarta z najkrótszym terminem. */
    @Query("SELECT * FROM packages WHERE productId = :productId AND closedAt IS NULL ORDER BY isOpened DESC, (expiresAt IS NULL), expiresAt, openedAt LIMIT 1")
    suspend fun openPackageFor(productId: Long): FoodPackage?

    @Insert
    suspend fun insertPackage(p: FoodPackage): Long

    @Update
    suspend fun updatePackage(p: FoodPackage)

    @Delete
    suspend fun deletePackage(p: FoodPackage)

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

    // --- Zjedzone posiłki
    @Query("SELECT * FROM meal_logs ORDER BY timestamp")
    fun mealLogs(): Flow<List<MealLog>>

    @Insert
    suspend fun insertMealLog(m: MealLog): Long

    @Update
    suspend fun updateMealLog(m: MealLog)

    @Query("DELETE FROM meal_logs WHERE id = :id")
    suspend fun deleteMealLog(id: Long)

    @Query("SELECT * FROM entries WHERE mealLogId = :id")
    suspend fun entriesOfMealLog(id: Long): List<Entry>

    // --- Waga
    @Query("SELECT * FROM weights ORDER BY timestamp")
    fun weights(): Flow<List<WeightEntry>>

    @Insert
    suspend fun insertWeight(w: WeightEntry): Long

    @Delete
    suspend fun deleteWeight(w: WeightEntry)

    // --- Kopia zapasowa
    @Query("SELECT * FROM weights") suspend fun allWeights(): List<WeightEntry>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putWeights(l: List<WeightEntry>)
    @Query("DELETE FROM weights") suspend fun wipeWeights()
    @Query("SELECT * FROM products") suspend fun allProducts(): List<Product>
    @Query("SELECT * FROM packages") suspend fun allPackages(): List<FoodPackage>
    @Query("SELECT * FROM entries") suspend fun allEntries(): List<Entry>
    @Query("SELECT * FROM meals") suspend fun allMeals(): List<Meal>
    @Query("SELECT * FROM meal_items") suspend fun allMealItems(): List<MealItem>
    @Query("SELECT * FROM meal_logs") suspend fun allMealLogs(): List<MealLog>
    @Query("SELECT * FROM goals") suspend fun allGoals(): List<Goals>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putProducts(l: List<Product>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putPackages(l: List<FoodPackage>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putEntries(l: List<Entry>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMeals(l: List<Meal>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMealItems(l: List<MealItem>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMealLogs(l: List<MealLog>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putGoals(l: List<Goals>)

    @Query("DELETE FROM products") suspend fun wipeProducts()
    @Query("DELETE FROM packages") suspend fun wipePackages()
    @Query("DELETE FROM entries") suspend fun wipeEntries()
    @Query("DELETE FROM meals") suspend fun wipeMeals()
    @Query("DELETE FROM meal_items") suspend fun wipeMealItems()
    @Query("DELETE FROM meal_logs") suspend fun wipeMealLogs()
    @Query("DELETE FROM goals") suspend fun wipeGoals()

    // --- Cele
    @Query("SELECT * FROM goals WHERE id = 1")
    fun goals(): Flow<Goals?>

    @Upsert
    suspend fun saveGoals(g: Goals)
}
