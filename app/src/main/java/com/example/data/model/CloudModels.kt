package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "SulthanDiviw",
    val watchlistCodes: List<String> = emptyList(),
    val tradingBalanceIdr: Double = 100_000_000.0,
    val equityValueIdr: Double = 100_000_000.0,
    val accountLocked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudWalletTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = WalletTxType.DEPOSIT.name,
    val amountIdr: Double = 0.0,
    val note: String = "",
    val timestampWib: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudEipoOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderId: String = "",
    val ticker: String = "",
    val companyName: String = "",
    val statusBadge: String = "CONFIRMED",
    val allocationType: String = "Pool",
    val lotOrdered: Long = 1L,
    val warrantBonusLots: Long = 0L,
    val pricePerShare: Double = 0.0,
    val orderValueIdr: Double = 0.0,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
