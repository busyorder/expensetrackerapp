package com.busyorder.expensetrackerapp.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.busyorder.expensetrackerapp.R
import com.busyorder.expensetrackerapp.models.Expense



class ExpenseAdapter(private val list: List<Expense>) : RecyclerView.Adapter<ExpenseAdapter.VH>() {
    inner class VH(view: View) : RecyclerView.ViewHolder(view) {
        val tvAmount: TextView = view.findViewById(R.id.tvAmount)
        val tvCategory: TextView = view.findViewById(R.id.tvCategory)
        val tvNote: TextView = view.findViewById(R.id.tvNote)
        val tvDate: TextView = view.findViewById(R.id.tvDate)
    }


    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_expense, parent, false)
        return VH(v)
    }


    override fun onBindViewHolder(holder: VH, position: Int) {
        val e = list[position]
        holder.tvAmount.text = "₹ ${String.format("%.2f", e.amount)}"
        holder.tvCategory.text = e.category
        holder.tvNote.text = e.note
        holder.tvDate.text = e.date
    }


    override fun getItemCount(): Int = list.size
}