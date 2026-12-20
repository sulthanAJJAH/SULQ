package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.local.SulqStorage
import com.example.data.model.CloudEipoOrder
import com.example.data.model.CloudUserProfile
import com.example.data.model.CloudWalletTransaction
import com.example.data.model.EipoOrder
import com.example.data.model.EipoTimelineStep
import com.example.data.model.WalletTransaction
import com.example.data.model.WalletTxType
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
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

class SulqFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Pengguna harus login Google sebelum mengakses Firestore.")
        }
        return uid
    }

    fun observeUserProfile(): Flow<CloudUserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { doc ->
                    if (!doc.exists()) null
                    else doc.toObject(CloudUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeTransactions(): Flow<List<WalletTransaction>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/transactions"
        emitAll(
            db.collection("users").document(uid).collection("transactions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudWalletTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { c ->
                        WalletTransaction(
                            id = c.id.ifBlank { "TX-${c.timestampWib.hashCode()}" },
                            type = enumValues<WalletTxType>().firstOrNull { it.name == c.type }
                                ?: WalletTxType.DEPOSIT,
                            amountIdr = c.amountIdr,
                            note = c.note,
                            timestampWib = c.timestampWib
                        )
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeEipoOrders(): Flow<List<EipoOrder>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/eipo_orders"
        emitAll(
            db.collection("users").document(uid).collection("eipo_orders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudEipoOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { c ->
                        val isDone = c.completed || c.statusBadge == "COMPLETED"
                        EipoOrder(
                            orderId = c.orderId.ifBlank { c.id },
                            ticker = c.ticker,
                            companyName = c.companyName,
                            statusBadge = c.statusBadge,
                            allocationType = c.allocationType,
                            lotOrdered = c.lotOrdered.toInt(),
                            warrantBonusLots = c.warrantBonusLots.toInt(),
                            pricePerShare = c.pricePerShare,
                            orderValueIdr = c.orderValueIdr,
                            isCompleted = isDone,
                            timeline = buildTimeline(isDone)
                        )
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureInitialProfile(
        displayName: String,
        watchlistCodes: List<String>,
        balanceIdr: Double = SulqStorage.DEFAULT_BALANCE_IDR
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().take(60).ifBlank { "SulthanDiviw" }
                val safeList = watchlistCodes.map { it.uppercase().take(10) }.distinct().take(50)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "watchlistCodes" to safeList,
                    "tradingBalanceIdr" to balanceIdr.coerceAtLeast(0.0),
                    "equityValueIdr" to balanceIdr.coerceAtLeast(0.0),
                    "accountLocked" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateWatchlist(codes: List<String>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val safeList = codes.map { it.uppercase().take(10) }.distinct().take(50)
            ref.update(
                mapOf(
                    "watchlistCodes" to safeList,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateBalanceAndEquity(balanceIdr: Double, equityIdr: Double): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "tradingBalanceIdr" to balanceIdr.coerceAtLeast(0.0),
                    "equityValueIdr" to equityIdr.coerceAtLeast(0.0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAccountLocked(locked: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "accountLocked" to locked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addTransaction(tx: WalletTransaction): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions"
        return try {
            val uid = requireUserId()
            require(tx.amountIdr > 0.0) { "Nominal transaksi harus lebih dari 0" }
            val safeId = tx.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100)
                .ifBlank { "TX-${System.currentTimeMillis()}" }
            val ref = db.collection("users").document(uid).collection("transactions").document(safeId)
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "type" to tx.type.name,
                "amountIdr" to tx.amountIdr,
                "note" to tx.note.take(160),
                "timestampWib" to tx.timestampWib.take(40).ifBlank { "WIB" },
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addEipoOrder(order: EipoOrder): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/eipo_orders"
        return try {
            val uid = requireUserId()
            val safeDocId = order.orderId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40)
            val ref = db.collection("users").document(uid).collection("eipo_orders").document(safeDocId)
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "orderId" to safeDocId,
                "ticker" to order.ticker.uppercase().take(10).ifBlank { "IPON" },
                "companyName" to order.companyName.take(120).ifBlank { "Emiten BEI" },
                "statusBadge" to if (order.statusBadge in listOf("CONFIRMED", "ALLOTTED", "COMPLETED")) order.statusBadge else "CONFIRMED",
                "allocationType" to if (order.allocationType == "Fixed") "Fixed" else "Pool",
                "lotOrdered" to order.lotOrdered.coerceIn(1, 1_000_000),
                "warrantBonusLots" to order.warrantBonusLots.coerceIn(0, 1_000_000),
                "pricePerShare" to order.pricePerShare.coerceAtLeast(1.0),
                "orderValueIdr" to order.orderValueIdr.coerceAtLeast(1.0),
                "completed" to order.isCompleted,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markEipoOrderCompleted(orderId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/eipo_orders/$orderId"
        return try {
            val uid = requireUserId()
            val safeDocId = orderId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40)
            val ref = db.collection("users").document(uid).collection("eipo_orders").document(safeDocId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "statusBadge" to "COMPLETED",
                    "completed" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private fun buildTimeline(completed: Boolean): List<EipoTimelineStep> {
        return listOf(
            EipoTimelineStep(
                title = "Penawaran Awal",
                subtitle = "Bookbuilding selesai & harga final ditetapkan",
                dateLabel = "Tahap 1 • Selesai",
                isDone = true,
                isCurrent = false
            ),
            EipoTimelineStep(
                title = "Penawaran Umum (Confirmed)",
                subtitle = "Pesanan terverifikasi, dana RDN teralokasi",
                dateLabel = if (completed) "Tahap 2 • Selesai" else "Tahap 2 • Aktif",
                isDone = true,
                isCurrent = !completed
            ),
            EipoTimelineStep(
                title = "Penjatahan Efek",
                subtitle = "Alokasi Pool & pengembalian selisih dana otomatis",
                dateLabel = if (completed) "Tahap 3 • Selesai" else "Tahap 3 • Menunggu",
                isDone = completed,
                isCurrent = false
            ),
            EipoTimelineStep(
                title = "Distribusi Saham",
                subtitle = "Saham & waran bonus masuk ke portofolio C-BEST",
                dateLabel = if (completed) "Tahap 4 • Selesai" else "Tahap 4 • Menunggu",
                isDone = completed,
                isCurrent = false
            )
        )
    }
}
