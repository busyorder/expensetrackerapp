package com.busyorder.expensetrackerapp

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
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
import kotlin.text.toFloat

class DailyReportActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var dbRef: DatabaseReference
    private lateinit var recyclerView: RecyclerView
    private lateinit var chart: BarChart
    private lateinit var tvTotalDaily: TextView

    private var currentDate: String = ""
    private val displayFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    private val internalFormat = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    private val expenses = mutableListOf<Expense>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_daily_report)

        // Toolbar (🔥 Fix)
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbarDaily)
        setSupportActionBar(toolbar)

        auth = FirebaseAuth.getInstance()
        val uid = auth.currentUser?.uid ?: return
        dbRef = FirebaseDatabase.getInstance().getReference("expenses").child(uid)

        recyclerView = findViewById(R.id.rvDailyExpenses)
        recyclerView.layoutManager = LinearLayoutManager(this)

        chart = findViewById(R.id.barChart)
        tvTotalDaily = findViewById(R.id.tvTotalDaily)

        val btnPreviousDay = findViewById<Button>(R.id.btnPreviousDay)
        val btnCurrentDay = findViewById<Button>(R.id.btnCurrentDay)

        // Default = today
        currentDate = dateFormat.format(Date())
        loadExpensesForDate(currentDate)

        // Previous day
        btnPreviousDay.setOnClickListener {
            val cal = Calendar.getInstance()
            cal.time = dateFormat.parse(currentDate)!!
            cal.add(Calendar.DAY_OF_YEAR, -1)
            currentDate = dateFormat.format(cal.time)
            loadExpensesForDate(currentDate)
        }

        // Today
        btnCurrentDay.setOnClickListener {
            currentDate = dateFormat.format(Date())
            loadExpensesForDate(currentDate)
        }

        // Bottom navigation (🔥 Fix)
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        bottomNav.selectedItemId = R.id.nav_daily

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, MainActivity::class.java))
                    true
                }
                R.id.nav_daily -> true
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

    private fun loadExpensesForDate(selectedDate: String) {
        dbRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                expenses.clear()
                var total = 0.0
                val catMap = HashMap<String, Float>()

                for (s in snapshot.children) {
                    val e = s.getValue(Expense::class.java) ?: continue

                    val normalDate = try {
                        val parsed = internalFormat.parse(e.date)
                        displayFormat.format(parsed!!)
                    } catch (ex: Exception) {
                        e.date
                    }

                    if (normalDate == selectedDate) {
                        expenses.add(e)
                        total += e.amount
                        catMap[e.category] = (catMap[e.category] ?: 0f) + e.amount.toFloat()
                    }
                }

                recyclerView.adapter = ExpenseAdapter(expenses)
                tvTotalDaily.text = "Total Expense ($selectedDate): ₹%.2f".format(total)
                setupChart(catMap)

                if (expenses.isEmpty()) {
                    Toast.makeText(this@DailyReportActivity, "No records for $selectedDate", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@DailyReportActivity, "Load failed: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun setupChart(catMap: Map<String, Float>) {
        val entries = ArrayList<BarEntry>()
        var index = 0

        for ((_, value) in catMap) {
            entries.add(BarEntry(index.toFloat(), value))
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
        chart.animateY(800)
        chart.invalidate()
    }
}
