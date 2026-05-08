package com.busyorder.expensetrackerapp

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.busyorder.expensetrackerapp.adapters.ExpenseAdapter
import com.busyorder.expensetrackerapp.models.Expense
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var dbRef: DatabaseReference
    private val expenses = ArrayList<Expense>()
    private lateinit var rv: RecyclerView
    private lateinit var chart: PieChart


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // ✅ Firebase Auth
        auth = FirebaseAuth.getInstance()
        val uid = auth.currentUser?.uid
        if (uid == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        // ✅ Permissions for SMS auto tracking (for SmsReceiver)
        requestSmsPermissions()

        // (Optional) Notification Listener for UPI notifications if you still use it
        checkUPINotificationAccess()

        // ✅ Database ref (expenses per user)
        dbRef = FirebaseDatabase.getInstance().reference.child("expenses").child(uid)

        // ✅ Toolbar
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)

        // ✅ RecyclerView
        rv = findViewById(R.id.rvExpenses)
        rv.layoutManager = LinearLayoutManager(this)

        // ✅ Pie Chart
        chart = findViewById(R.id.pieChart)

        // ✅ Floating Add Button (shows ad + opens AddExpenseActivity)
        val fabAdd = findViewById<FloatingActionButton>(R.id.fabAdd)
        fabAdd.setOnClickListener {
            startActivity(Intent(this, AddExpenseActivity::class.java))
        }

        // ✅ Load today's expenses from Firebase
        loadExpenses()

        // ✅ Bottom Navigation
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        bottomNav.selectedItemId = R.id.nav_home
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> true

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

    // 🔐 Ask SMS permissions for auto tracking (SmsReceiver)
    private fun requestSmsPermissions() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {

            val permissions = mutableListOf(
                android.Manifest.permission.RECEIVE_SMS,
                android.Manifest.permission.READ_SMS
            )

            // Notification permission required from Android 13 (API 33)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                permissions.add(android.Manifest.permission.POST_NOTIFICATIONS)
            }

            requestPermissions(permissions.toTypedArray(), 200)
        }
    }
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }


    // (Optional) For NotificationListener-based UPI tracking
    private fun checkUPINotificationAccess() {
        val enabled = NotificationManagerCompat.getEnabledListenerPackages(this)
        if (!enabled.contains(packageName)) {
            Toast.makeText(
                this,
                "To enable auto UPI tracking, allow notification access.",
                Toast.LENGTH_LONG
            ).show()
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    }

    // Normalize Firebase date formats to dd-MM-yyyy
    private fun formatFirebaseDate(dateString: String): String {
        val formats = listOf("dd-MM-yyyy", "dd/MM/yyyy", "yyyy-MM-dd")
        for (f in formats) {
            try {
                val parsed = SimpleDateFormat(f, Locale.getDefault()).parse(dateString)
                return SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(parsed!!)
            } catch (_: Exception) { }
        }
        return dateString
    }

    // ✅ Load only today's expenses
    private fun loadExpenses() {
        dbRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                expenses.clear()
                val catMap = HashMap<String, Double>()
                val today = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())

                for (s in snapshot.children) {
                    val e = s.getValue(Expense::class.java) ?: continue
                    e.id = s.key ?: ""

                    val formattedDate = formatFirebaseDate(e.date)
                    if (formattedDate == today) {
                        expenses.add(e)
                        catMap[e.category] = (catMap[e.category] ?: 0.0) + e.amount
                    }
                }

                rv.adapter = ExpenseAdapter(expenses.reversed())
                setupChart(catMap)
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(
                    this@MainActivity,
                    "Load failed: ${error.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        })
    }

    // ✅ Setup pie chart for today's spending by category
    private fun setupChart(catMap: Map<String, Double>) {
        val entries = ArrayList<PieEntry>()
        for ((category, amount) in catMap) {
            entries.add(PieEntry(amount.toFloat(), category))
        }

        if (entries.isEmpty()) {
            chart.clear()
            chart.centerText = "No data yet"
            chart.invalidate()
            return
        }

        val dataSet = PieDataSet(entries, "Spending Categories")
        dataSet.sliceSpace = 2f
        dataSet.valueTextSize = 12f
        dataSet.colors = listOf(
            ContextCompat.getColor(this, R.color.purple_200),
            ContextCompat.getColor(this, R.color.teal_200),
            ContextCompat.getColor(this, R.color.purple_700),
            ContextCompat.getColor(this, android.R.color.holo_blue_light),
            ContextCompat.getColor(this, android.R.color.holo_orange_light)
        )

        val pieData = PieData(dataSet)
        chart.data = pieData
        chart.description.isEnabled = false
        chart.centerText = "Expenses"
        chart.setEntryLabelColor(ContextCompat.getColor(this, android.R.color.black))
        chart.setUsePercentValues(true)
        chart.animateY(1000)
        chart.invalidate()
    }
}
