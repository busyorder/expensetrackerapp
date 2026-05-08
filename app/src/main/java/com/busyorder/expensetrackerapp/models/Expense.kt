package com.busyorder.expensetrackerapp.models

data class Expense(
    var id: String = "",
    var title: String = "",
    var category: String = "",
    var amount: Double = 0.0,
    var date: String = "" ,  // e.g. "24-11-2025"
    var note: String = ""
)
