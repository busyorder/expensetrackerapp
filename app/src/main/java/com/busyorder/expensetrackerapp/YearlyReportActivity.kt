package com.busyorder.expensetrackerapp

import android.content.Intent
import android.os.Bundle
import android.util.Log.e
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.busyorder.expensetrackerapp.adapters.ExpenseAdapter
import com.busyorder.expensetrackerapp.models.Expense
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.text.SimpleDateFormat
import java.util.*

class YearlyReportActivity : AppCompatActivity() {

    private lateinit var dbRef: DatabaseReference
    private val expenses = ArrayList<Expense>()
    private lateinit var rv: RecyclerView
    private lateinit var chart: BarChart
    private lateinit var tvTotalYearly: TextView
    private lateinit var tvSelectedYear: TextView

    private val calendar = Calendar.getInstance()   // keep val

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_yearly_report)

        // 🔥 Toolbar fix
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbarYearly)
        setSupportActionBar(toolbar)

        val auth = FirebaseAuth.getInstance()
        val uid = auth.currentUser?.uid ?: return
        dbRef = FirebaseDatabase.getInstance()
            .reference.child("expenses").child(uid)

        rv = findViewById(R.id.rvYearlyExpenses)
        rv.layoutManager = LinearLayoutManager(this)

        chart = findViewById(R.id.barChartYearly)
        tvTotalYearly = findViewById(R.id.tvTotalYearly)
        tvSelectedYear = findViewById(R.id.tvSelectedYear)

        val btnPrev = findViewById<Button>(R.id.btnPrevYear)
        val btnNext = findViewById<Button>(R.id.btnNextYear)

        updateYearLabel()
        loadYearlyExpenses()

        // Previous Year
        btnPrev.setOnClickListener {
            calendar.add(Calendar.YEAR, -1)
            updateYearLabel()
            loadYearlyExpenses()
        }

        // Next Year (🔥 Prevent future years)
        btnNext.setOnClickListener {
            val temp = calendar.clone() as Calendar
            temp.add(Calendar.YEAR, 1)

            val now = Calendar.getInstance()

            if (temp.after(now)) {
                Toast.makeText(this, "Future years not available", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // do NOT reassign calendar
            calendar.timeInMillis = temp.timeInMillis

            updateYearLabel()
            loadYearlyExpenses()
        }

        // 🔥 Bottom navigation fix
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        bottomNav.selectedItemId = R.id.nav_yearly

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
                R.id.nav_yearly -> true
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

    private fun updateYearLabel() {
        val yearFormat = SimpleDateFormat("yyyy", Locale.getDefault())
        tvSelectedYear.text = yearFormat.format(calendar.time)
    }

    private fun parseDateSafely(dateStr: String): Date? {
        val formats = listOf(
            "dd/MM/yyyy",
            "dd-MM-yyyy",
            "yyyy-MM-dd"
        )

        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.getDefault())
                return sdf.parse(dateStr)
            } catch (_: Exception) {}
        }
        return null
    }
    private fun loadYearlyExpenses() {

        val selectedYearInt = calendar.get(Calendar.YEAR)

        dbRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {

                expenses.clear()
                val monthMap = HashMap<Int, Double>()
                var total = 0.0

                for (s in snapshot.children) {

                    val e = s.getValue(Expense::class.java) ?: continue

                    val parsedDate = parseDateSafely(e.date) ?: continue

                    val cal = Calendar.getInstance()
                    cal.time = parsedDate

                    val year = cal.get(Calendar.YEAR)
                    val month = cal.get(Calendar.MONTH)

                    if (year == selectedYearInt) {
                        expenses.add(e)
                        total += e.amount
                        monthMap[month] = (monthMap[month] ?: 0.0) + e.amount
                    }
                }

                rv.adapter = ExpenseAdapter(expenses.reversed())

                setupBarChart(monthMap)

                tvTotalYearly.text =
                    "Total Yearly Expense: ₹%.2f".format(total)

                if (expenses.isEmpty()) {
                    Toast.makeText(
                        this@YearlyReportActivity,
                        "No records for $selectedYearInt",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(
                    this@YearlyReportActivity,
                    "Error: ${error.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        })
    }

    private fun setupBarChart(monthMap: Map<Int, Double>) {
        val entries = ArrayList<BarEntry>()

        val months = arrayOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )

        for (i in 0..11) {
            val amount = monthMap[i] ?: 0.0
            entries.add(BarEntry(i.toFloat(), amount.toFloat()))
        }

        val dataSet = BarDataSet(entries, "Expenses by Month")
        dataSet.valueTextSize = 12f

        // 🔥 Use ONLY colors you actually have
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

        val xAxis = chart.xAxis
        xAxis.position = XAxis.XAxisPosition.BOTTOM
        xAxis.granularity = 1f
        xAxis.valueFormatter = IndexAxisValueFormatter(months.toList())

        chart.animateY(1000)
        chart.invalidate()
    }
}
