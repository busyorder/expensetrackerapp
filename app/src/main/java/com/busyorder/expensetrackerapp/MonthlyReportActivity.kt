package com.busyorder.expensetrackerapp

import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.busyorder.expensetrackerapp.adapters.ExpenseAdapter
import com.busyorder.expensetrackerapp.models.Expense
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.text.SimpleDateFormat
import java.util.*

class MonthlyReportActivity : AppCompatActivity() {

    private lateinit var dbRef: DatabaseReference
    private val expenses = ArrayList<Expense>()
    private lateinit var rv: RecyclerView
    private lateinit var chart: BarChart
    private lateinit var tvTotalMonthly: TextView
    private lateinit var tvSelectedMonth: TextView

    private val calendar = Calendar.getInstance()

    private val MONTHLY_LIMIT = 10000.0
    private val CHANNEL_ID = "budget_alert_channel"


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_monthly_report)

        // Toolbar (🔥 Fix)
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbarMonthly)
        setSupportActionBar(toolbar)

        val auth = FirebaseAuth.getInstance()
        val uid = auth.currentUser?.uid ?: return
        dbRef = FirebaseDatabase.getInstance()
            .reference.child("expenses").child(uid)

        rv = findViewById(R.id.rvMonthlyExpenses)
        rv.layoutManager = LinearLayoutManager(this)

        chart = findViewById(R.id.barChartMonthly)
        tvTotalMonthly = findViewById(R.id.tvTotalMonthly)
        tvSelectedMonth = findViewById(R.id.tvSelectedMonth)

        val btnPrev = findViewById<Button>(R.id.btnPrevMonth)
        val btnNext = findViewById<Button>(R.id.btnNextMonth)

        updateMonthLabel()
        loadMonthlyExpenses()

        createNotificationChannel()


        // Previous Month
        btnPrev.setOnClickListener {
            calendar.add(Calendar.MONTH, -1)
            updateMonthLabel()
            loadMonthlyExpenses()
        }

        // Next Month (🔥 Prevent future months)
        btnNext.setOnClickListener {
            val temp = calendar.clone() as Calendar
            temp.add(Calendar.MONTH, 1)

            val now = Calendar.getInstance()

            if (temp.after(now)) {
                Toast.makeText(this, "Future months not available", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            calendar.timeInMillis = temp.timeInMillis
            updateMonthLabel()
            loadMonthlyExpenses()
        }

        // Bottom Navigation (🔥 Fix)
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        bottomNav.selectedItemId = R.id.nav_monthly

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
                R.id.nav_monthly -> true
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

    private fun updateMonthLabel() {
        val monthFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        tvSelectedMonth.text = monthFormat.format(calendar.time)
    }

    private fun loadMonthlyExpenses() {
        val formats = listOf(
            SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()),
            SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()),
            SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        )
        val monthFormat = SimpleDateFormat("MM/yyyy", Locale.getDefault())
        val selectedMonth = monthFormat.format(calendar.time)

        dbRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                expenses.clear()
                val catMap = HashMap<String, Double>()
                var total = 0.0

                for (s in snapshot.children) {
                    val e = s.getValue(Expense::class.java) ?: continue
                    val rawDate = e.date

                    // Convert ANY format to MM/yyyy
                    var expenseMonth = ""
                    for (f in formats) {
                        try {
                            val parsed = f.parse(rawDate)
                            expenseMonth = monthFormat.format(parsed!!)
                            break
                        } catch (_: Exception) {}
                    }

                    if (expenseMonth == selectedMonth) {
                        expenses.add(e)
                        total += e.amount
                        catMap[e.category] = (catMap[e.category] ?: 0.0) + e.amount
                    }
                }

                rv.adapter = ExpenseAdapter(expenses.reversed())
                setupBarChart(catMap)

                tvTotalMonthly.text =
                    "Total Monthly Expense: ₹%.2f".format(total)

                // ✅ LIMIT CHECK (NO MORE WARNING)
                if (total > MONTHLY_LIMIT) {
                    sendBudgetExceededNotification(total)
                }

                if (expenses.isEmpty()) {
                    Toast.makeText(
                        this@MonthlyReportActivity,
                        "No records for $selectedMonth",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(
                    this@MonthlyReportActivity,
                    "Error: ${error.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        })
    }

    private fun createNotificationChannel() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                CHANNEL_ID,
                "Budget Alerts",
                android.app.NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Monthly budget limit alerts"
                enableVibration(true)
                setSound(
                    android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI,
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                        .build()
                )
            }

            val manager = getSystemService(android.app.NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun sendBudgetExceededNotification(total: Double) {

        val notification = androidx.core.app.NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_warning) // use any warning icon
            .setContentTitle("⚠ Monthly Budget Exceeded")
            .setContentText("You spent ₹%.2f this month (Limit ₹10,000)".format(total))
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setSound(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI)
            .setVibrate(longArrayOf(0, 500, 500, 500))
            .build()

        val manager =
            getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager

        manager.notify(1001, notification)
    }



    private fun setupBarChart(catMap: Map<String, Double>) {
        val entries = ArrayList<BarEntry>()
        var index = 0

        for ((_, amount) in catMap) {
            entries.add(BarEntry(index.toFloat(), amount.toFloat()))
            index++
        }

        val dataSet = BarDataSet(entries, "Expenses by Category")
        dataSet.valueTextSize = 12f
        dataSet.colors = listOf(
            ContextCompat.getColor(this, R.color.purple_200),
            ContextCompat.getColor(this, R.color.teal_200),
            ContextCompat.getColor(this, R.color.orange_accent),
            ContextCompat.getColor(this, R.color.blue_accent),
            ContextCompat.getColor(this, R.color.green_accent)
        )

        val barData = BarData(dataSet)
        chart.data = barData
        chart.description.isEnabled = false
        chart.animateY(1000)
        chart.invalidate()
    }
}
