package com.example.data

import android.content.Context
import com.example.R
import com.example.model.BudgetCategory
import com.example.model.BudgetSettings
import com.example.model.ExpenseItem
import com.example.util.CategoryCatalog
import com.example.util.DateUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SpendFlowRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUid != null) {
            check(uid == expectedUid) { "Signed-in user changed; refusing cross-user write." }
        }
        return uid
    }

    fun observeBudgetSettings(userId: String): Flow<BudgetSettings?> = flow {
        val path = "users/$userId/settings/budget"
        emitAll(
            db.collection("users").document(userId)
                .collection("settings").document("budget")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            BudgetSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, userId, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeCategories(userId: String): Flow<List<BudgetCategory>> = flow {
        val path = "users/$userId/categories"
        emitAll(
            db.collection("users").document(userId)
                .collection("categories")
                .orderBy("sortOrder", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BudgetCategory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeExpenses(userId: String): Flow<List<ExpenseItem>> = flow {
        val path = "users/$userId/expenses"
        emitAll(
            db.collection("users").document(userId)
                .collection("expenses")
                .orderBy("expenseDateEpochDay", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ExpenseItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, userId, OperationType.LIST, path)
                    throw error
                }
        )
    }

    /**
     * Initializes default monthly budget settings and intuitive expense categories (including Petrol)
     * once for a new user account without creating any placeholder expenses.
     */
    suspend fun ensureDefaultsInitialized(userId: String): Result<Unit> {
        val settingsPath = "users/$userId/settings/budget"
        return try {
            val uid = requireUserId(userId)
            val settingsRef = db.collection("users").document(uid)
                .collection("settings").document("budget")
            val existingSettings = settingsRef.get().await()
            if (existingSettings.exists()) {
                return Result.success(Unit)
            }

            val categoriesCol = db.collection("users").document(uid).collection("categories")
            val existingCats = categoriesCol.limit(1).get().await()

            val batch = db.batch()
            val defaultTotalBudget = CategoryCatalog.defaultTemplates.sumOf { it.allocatedBudgetCents }
            batch.set(
                settingsRef,
                mapOf(
                    "userId" to uid,
                    "monthlyBudgetCents" to defaultTotalBudget,
                    "alertThresholdPercent" to 80L,
                    "alertsEnabled" to true,
                    "currencyCode" to "USD",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (existingCats.isEmpty) {
                CategoryCatalog.defaultTemplates.forEach { tpl ->
                    val catRef = categoriesCol.document(tpl.id)
                    batch.set(
                        catRef,
                        mapOf(
                            "userId" to uid,
                            "name" to tpl.name,
                            "iconKey" to tpl.iconKey,
                            "colorHex" to tpl.colorHex,
                            "allocatedBudgetCents" to tpl.allocatedBudgetCents,
                            "sortOrder" to tpl.sortOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, settingsPath)
            Result.failure(e)
        }
    }

    suspend fun saveBudgetSettings(
        userId: String,
        monthlyBudgetCents: Long,
        alertThresholdPercent: Long,
        alertsEnabled: Boolean,
        currencyCode: String
    ): Result<Unit> {
        val path = "users/$userId/settings/budget"
        return try {
            val uid = requireUserId(userId)
            val clampedBudget = monthlyBudgetCents.coerceIn(0L, 100_000_000_000L)
            val clampedThreshold = alertThresholdPercent.coerceIn(50L, 100L)
            val cleanCurrency = currencyCode.trim().uppercase().take(5).ifEmpty { "USD" }

            val docRef = db.collection("users").document(uid)
                .collection("settings").document("budget")
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "monthlyBudgetCents" to clampedBudget,
                        "alertThresholdPercent" to clampedThreshold,
                        "alertsEnabled" to alertsEnabled,
                        "currencyCode" to cleanCurrency,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "monthlyBudgetCents" to clampedBudget,
                        "alertThresholdPercent" to clampedThreshold,
                        "alertsEnabled" to alertsEnabled,
                        "currencyCode" to cleanCurrency,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCategory(
        userId: String,
        existingCategoryId: String?,
        name: String,
        iconKey: String,
        colorHex: String,
        allocatedBudgetCents: Long,
        sortOrder: Long
    ): Result<Unit> {
        val trimmedName = name.trim().take(40)
        if (trimmedName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Category name cannot be empty."))
        }
        val cleanIcon = iconKey.trim().take(32).ifEmpty { "shopping" }
        val cleanColor = colorHex.trim().take(10).ifEmpty { "#10B981" }
        val cleanBudget = allocatedBudgetCents.coerceIn(0L, 100_000_000_000L)
        val cleanSort = sortOrder.coerceIn(0L, 1000L)

        var path = "users/$userId/categories"
        return try {
            val uid = requireUserId(userId)
            val col = db.collection("users").document(uid).collection("categories")
            if (existingCategoryId.isNullOrBlank()) {
                val docRef = col.document()
                path = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to trimmedName,
                        "iconKey" to cleanIcon,
                        "colorHex" to cleanColor,
                        "allocatedBudgetCents" to cleanBudget,
                        "sortOrder" to cleanSort,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val docRef = col.document(existingCategoryId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "name" to trimmedName,
                        "iconKey" to cleanIcon,
                        "colorHex" to cleanColor,
                        "allocatedBudgetCents" to cleanBudget,
                        "sortOrder" to cleanSort,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingCategoryId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(userId: String, categoryId: String): Result<Unit> {
        val path = "users/$userId/categories/$categoryId"
        return try {
            val uid = requireUserId(userId)
            require(categoryId.isNotBlank()) { "Category ID cannot be blank" }
            db.collection("users").document(uid)
                .collection("categories").document(categoryId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveExpense(
        userId: String,
        existingExpenseId: String?,
        category: BudgetCategory,
        amountCents: Long,
        note: String,
        expenseDateEpochDay: Long
    ): Result<Unit> {
        if (amountCents < 1L || amountCents > 100_000_000_000L) {
            return Result.failure(IllegalArgumentException("Amount must be greater than zero."))
        }
        val cleanNote = note.trim().take(120)
        val cleanDay = expenseDateEpochDay.coerceIn(-36500L, 73000L)
        val yearMonth = DateUtils.yearMonthFromEpochDay(cleanDay)
        val cleanCatId = category.id.ifBlank { "cat_general" }
        val cleanCatName = category.name.trim().take(40).ifEmpty { "Expense" }
        val cleanIcon = category.iconKey.trim().take(32).ifEmpty { "shopping" }
        val cleanColor = category.colorHex.trim().take(10).ifEmpty { "#10B981" }

        var path = "users/$userId/expenses"
        return try {
            val uid = requireUserId(userId)
            val col = db.collection("users").document(uid).collection("expenses")
            if (existingExpenseId.isNullOrBlank()) {
                val docRef = col.document()
                path = docRef.path
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "categoryId" to cleanCatId,
                        "categoryName" to cleanCatName,
                        "categoryIconKey" to cleanIcon,
                        "categoryColorHex" to cleanColor,
                        "amountCents" to amountCents,
                        "note" to cleanNote,
                        "expenseDateEpochDay" to cleanDay,
                        "yearMonth" to yearMonth,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val docRef = col.document(existingExpenseId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "categoryId" to cleanCatId,
                        "categoryName" to cleanCatName,
                        "categoryIconKey" to cleanIcon,
                        "categoryColorHex" to cleanColor,
                        "amountCents" to amountCents,
                        "note" to cleanNote,
                        "expenseDateEpochDay" to cleanDay,
                        "yearMonth" to yearMonth,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingExpenseId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(userId: String, expenseId: String): Result<Unit> {
        val path = "users/$userId/expenses/$expenseId"
        return try {
            val uid = requireUserId(userId)
            require(expenseId.isNotBlank()) { "Expense ID cannot be blank" }
            db.collection("users").document(uid)
                .collection("expenses").document(expenseId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfAuthenticated(
        error: Throwable,
        userId: String,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
