package com.busyorder.expensetrackerapp.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SmsMessage
import androidx.core.app.NotificationCompat
import com.busyorder.expensetrackerapp.R
import com.busyorder.expensetrackerapp.models.Expense
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import java.text.SimpleDateFormat
import java.util.*

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        if (intent?.action != "android.provider.Telephony.SMS_RECEIVED") return

        val bundle = intent.extras ?: return
        val pdus = bundle["pdus"] as? Array<*> ?: return

        val sb = StringBuilder()
        for (pdu in pdus) {
            val format = bundle.getString("format")
            val sms = SmsMessage.createFromPdu(pdu as ByteArray, format)
            sb.append(sms.displayMessageBody)
        }


        val message = sb.toString()

        // ---- Extract amount ----
        val amountRegex = Regex("(₹|rs\\.?|inr)\\s?([0-9,]+\\.?[0-9]*)", RegexOption.IGNORE_CASE)
        val match = amountRegex.find(message) ?: return
        val amount = match.groupValues[2].replace(",", "").toDoubleOrNull() ?: return

        // ---- Duplicate protection ----
        val prefs = context.getSharedPreferences("auto_sms", Context.MODE_PRIVATE)
        val today = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date())
        val msgHash = (message + today).hashCode().toString()

        if (prefs.getString("last_hash", "") == msgHash) return // Already added
        prefs.edit().putString("last_hash", msgHash).apply()

        // ---- Guess merchant/payee (simple like your original logic) ----
        val receiver = when {
            message.contains("to ", true) ->
                message.substringAfter("to ", "").substringBefore(".").trim()
            message.contains("at ", true) ->
                message.substringAfter("at ", "").substringBefore(".").trim()
            message.contains("for ", true) ->
                message.substringAfter("for ", "").substringBefore(".").trim()
            else -> "UPI Payment"
        }

        val category = detectCategory(receiver, message)

        val auth = FirebaseAuth.getInstance()
        val uid = auth.currentUser?.uid ?: return

        val ref = FirebaseDatabase.getInstance().getReference("expenses").child(uid)
        val expenseId = ref.push().key ?: return

        val expense = Expense(
            id = expenseId,
            title = receiver,
            category = category,
            amount = amount,
            date = today,
            note = "Auto-added "
        )

        ref.child(expenseId)
            .setValue(expense)
            .addOnSuccessListener {
                android.util.Log.d("FIREBASE", "Write success")
                showNotification(context, expense)
            }
            .addOnFailureListener {
                android.util.Log.e("FIREBASE", "Write failed: ${it.message}")
            }
    }

    // ---- Auto category (same as before) ----
    private fun detectCategory(receiver: String, msg: String): String {
        val text = (receiver + msg).lowercase()

        return when {
            listOf("zomato", "swiggy", "kfc", "pizza", "burger", "restaurant", "food").any { it in text } -> "Food & Drinks"
            listOf("amazon", "myntra", "ajio", "shop", "shopping", "mall").any { it in text } -> "Shopping"
            listOf("petrol", "fuel", "gas", "hp", "shell", "indian oil").any { it in text } -> "Fuel"
            listOf("ola", "uber", "bus", "train", "flight", "travel", "ticket").any { it in text } -> "Travel"
            listOf("electricity", "water", "mobile bill", "recharge", "dth").any { it in text } -> "Bills & Recharge"
            listOf("rent", "apartment", "room", "hostel").any { it in text } -> "Rent"
            listOf("pharmacy", "hospital", "dr.", "medical", "clinic").any { it in text } -> "Medical"
            listOf("school", "college", "tuition", "fees", "exam").any { it in text } -> "Education"
            else -> "Online UPI Payment"
        }
    }

    private fun showNotification(context: Context, expense: Expense) {
        val channelId = "auto_expense_detect"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            notificationManager.getNotificationChannel(channelId) == null
        ) {
            val channel = NotificationChannel(
                channelId,
                "Auto Expense Detection",
                NotificationManager.IMPORTANCE_HIGH
            )
            notificationManager.createNotificationChannel(channel)
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("💸 Expense Detected – ₹${expense.amount.toInt()}")
            .setContentText("${expense.title} • ${expense.category}")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)   // sound + vibration
            .build()

        notificationManager.notify((System.currentTimeMillis() % 100000).toInt(), notification)
    }
}
