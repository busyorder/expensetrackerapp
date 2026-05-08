package com.busyorder.expensetrackerapp

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import java.text.SimpleDateFormat
import java.util.*

class AddExpenseActivity : AppCompatActivity() {

    private lateinit var etAmount: TextInputEditText
    private lateinit var autoCategory: AutoCompleteTextView
    private lateinit var etNote: TextInputEditText
    private lateinit var etDate: TextInputEditText
    private lateinit var btnSave: ExtendedFloatingActionButton

    private lateinit var amountLayout: TextInputLayout
    private lateinit var categoryLayout: TextInputLayout
    private lateinit var dateLayout: TextInputLayout

    private val MONTHLY_LIMIT = 10000.0
    private val CHANNEL_ID = "budget_alert_channel"
    private var alertedThisMonth = false

    private lateinit var auth: FirebaseAuth
    private val calendar = Calendar.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_expense)

        // Toolbar
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbarAdd)
        setSupportActionBar(toolbar)

        // Firebase
        auth = FirebaseAuth.getInstance()
        val uid = auth.currentUser?.uid ?: run {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }



        val dbRef = FirebaseDatabase.getInstance().reference
            .child("expenses")
            .child(uid)

        // Views
        etAmount = findViewById(R.id.etAmount)
        autoCategory = findViewById(R.id.autoCategory)
        etNote = findViewById(R.id.etNote)
        etDate = findViewById(R.id.etDate)
        btnSave = findViewById(R.id.btnSave)

        amountLayout = findViewById(R.id.amountLayout)
        categoryLayout = findViewById(R.id.categoryDropdownLayout)
        dateLayout = findViewById(R.id.dateLayout)

        // Category Dropdown
        val categories = listOf(
            "Food", "Transport", "Bills", "Shopping",
            "Entertainment", "Health", "Other"
        )

        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_dropdown_item_1line,
            categories
        )
        autoCategory.setAdapter(adapter)

        // Date Picker
        val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        etDate.setText(dateFormat.format(calendar.time))

        etDate.setOnClickListener {
            val dp = DatePickerDialog(
                this,
                { _, year, month, day ->
                    calendar.set(year, month, day)

                    etDate.setText(dateFormat.format(calendar.time))
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            )

            dp.show()
        }

        // Save Button
        btnSave.setOnClickListener {

            clearErrors()

            val amountStr = etAmount.text.toString().trim()
            val category = autoCategory.text.toString().trim()
            val note = etNote.text.toString().trim()
            val date = etDate.text.toString().trim()

            var valid = true

            if (amountStr.isEmpty()) {
                amountLayout.error = "Enter amount"
                valid = false
            }

            if (category.isEmpty()) {
                categoryLayout.error = "Select category"
                valid = false
            }

            if (date.isEmpty()) {
                dateLayout.error = "Select date"
                valid = false
            }

            val amount = amountStr.toDoubleOrNull()
            if (amount == null || amount <= 0) {
                amountLayout.error = "Enter a valid amount"
                valid = false
            }

            if (!valid) return@setOnClickListener

            btnSave.isEnabled = false
            btnSave.text = "Saving..."

            val key = dbRef.push().key ?: return@setOnClickListener

            val expenseData = mapOf(
                "id" to key,
                "amount" to amount,
                "category" to category,
                "note" to note,
                "date" to date
            )

            dbRef.child(key).setValue(expenseData)
                .addOnSuccessListener {

                    // 🔹 Check monthly total
                    dbRef.get().addOnSuccessListener { snapshot ->

                        var monthlyTotal = 0.0
                        val currentMonth = SimpleDateFormat("MM/yyyy", Locale.getDefault())
                            .format(Date())

                        for (child in snapshot.children) {
                            val expenseDate = child.child("date").getValue(String::class.java)
                            val expenseAmount = child.child("amount").getValue(Double::class.java)

                            if (expenseDate != null && expenseAmount != null) {
                                try {
                                    val parsedDate = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                                        .parse(expenseDate)

                                    val expenseMonth = SimpleDateFormat("MM/yyyy", Locale.getDefault())
                                        .format(parsedDate!!)

                                    if (expenseMonth == currentMonth) {
                                        monthlyTotal += expenseAmount
                                    }

                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }
                        }

                        if (monthlyTotal > MONTHLY_LIMIT && !alertedThisMonth) {
                            sendBudgetExceededNotification(monthlyTotal)
                            alertedThisMonth = true
                        }
                    }

                    Toast.makeText(this, "Expense added successfully!", Toast.LENGTH_SHORT).show()
                    clearFields()
                    btnSave.isEnabled = true
                    btnSave.text = "Save Expense"
                }

                .addOnFailureListener {
                    Toast.makeText(this, "Error: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
                    btnSave.isEnabled = true
                    btnSave.text = "Save Expense"
                }
        }

        // Bottom Navigation
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigationAdd)
        bottomNav.selectedItemId = R.id.nav_home

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, MainActivity::class.java))
                    true
                }
                R.id.nav_daily -> {
                    startActivity(Intent(this, DailyReportActivity::class.java))
                    true
                }
                R.id.nav_monthly -> {
                    startActivity(Intent(this, MonthlyReportActivity::class.java))
                    true
                }
                R.id.nav_yearly -> {
                    startActivity(Intent(this, YearlyReportActivity::class.java))
                    true
                }
                R.id.nav_logout -> {
                    FirebaseAuth.getInstance().signOut()
                    startActivity(Intent(this, LoginActivity::class.java))
                    finish()
                    true
                }
                else -> false
            }
        }
    }

    private fun clearErrors() {
        amountLayout.error = null
        categoryLayout.error = null
        dateLayout.error = null
    }

    private fun clearFields() {
        etAmount.text?.clear()
        autoCategory.text?.clear()
        etNote.text?.clear()
        etDate.setText(SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date()))
    }

    // 🔹 Notification Trigger
    private fun sendBudgetExceededNotification(total: Double) {
        val notification = androidx.core.app.NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_warning)
            .setContentTitle("⚠ Monthly Budget Exceeded")
            .setContentText("You spent ₹%.2f (Limit ₹10,000)".format(total))
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setSound(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI)
            .setVibrate(longArrayOf(0, 500, 500, 500))
            .build()

        val manager =
            getSystemService(android.content.Context.NOTIFICATION_SERVICE)
                    as android.app.NotificationManager

        manager.notify(1001, notification)
    }
}
