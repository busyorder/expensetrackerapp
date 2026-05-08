package com.busyorder.expensetrackerapp.services

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.busyorder.expensetrackerapp.models.Expense
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import java.text.SimpleDateFormat
import java.util.*

class NotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val packageName = sbn.packageName ?: return

        // Supported UPI & Bank apps
        val allowedPackages = listOf(
            "com.google.android.apps.nbu.paisa.user",   // Google Pay (GPay)
            "com.phonepe.app",                          // PhonePe
            "net.one97.paytm",                        // Paytm
            "in.amazon.mShop.android.shopping",       // Amazon Pay
            "com.sbi.upi",                            // SBI
            "com.axis.mobile",                        // Axis Bank
            "com.snapwork.hdfc",                      // HDFC Bank
            "com.csam.icici.bank.imobile",            // ICICI Bank
            "com.msf.kbank.mobile",                   // Kotak
            "com.yesbank.mobile",                     // Yes Bank
            "com.google.android.gms",                 // Google Core Alerts
            "com.android.mms"                          // SMS-style bank notification
        )

        if (packageName !in allowedPackages) return

        // Get full message text
        val text = (notification.extras.getCharSequence("android.bigText")
            ?: notification.extras.getCharSequence("android.text"))
            ?.toString() ?: return

        // Detect outgoing payment only
        val confirmedDebitPatterns = listOf(
            "paid to",
            "sent to",
            "debited from",
            "transaction successful",
            "upi ref",
            "utr",
            "ref no"
        )

        val isConfirmedDebit = confirmedDebitPatterns.any {
            text.contains(it, ignoreCase = true)
        }

        if (!isConfirmedDebit) return


        // Extract amount
        val amountRegex = Regex("(₹|Rs\\.?|INR)\\s?([0-9,]+(\\.[0-9]+)?)")
        val match = amountRegex.find(text) ?: return
        val amount = match.groupValues[2].replace(",", "").toDoubleOrNull() ?: return

        // Extract Receiver / Merchant
        val receiver = when {
            text.contains("to ", true) ->
                text.substringAfter("to ").substringBefore("\n").substringBefore(".").trim()
            text.contains("for ", true) ->
                text.substringAfter("for ").substringBefore("\n").substringBefore(".").trim()
            else -> "Online UPI Payment"
        }

        // Save to Firebase
        val today = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val ref = FirebaseDatabase.getInstance().getReference("expenses").child(uid)
        val expenseId = ref.push().key ?: return

        val expense = Expense(
            id = expenseId,
            title = receiver,
            category = "Online UPI Payment",
            amount = amount,
            date = today,
            note = "Auto-added"
        )

        ref.child(expenseId).setValue(expense)
    }
}
