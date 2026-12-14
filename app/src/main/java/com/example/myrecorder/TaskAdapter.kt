package com.example.myrecorder

import android.graphics.Paint
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import java.util.Date

class TaskAdapter(
    private val onTaskCheckChanged: (TaskItem, Boolean) -> Unit,
    private val onTaskDeleted: (TaskItem) -> Unit
) : ListAdapter<TaskItem, TaskAdapter.TaskViewHolder>(TaskDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TaskViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_task, parent, false)
        return TaskViewHolder(view)
    }

    override fun onBindViewHolder(holder: TaskViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class TaskViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val checkBox: CheckBox = itemView.findViewById(R.id.checkBoxTask)
        private val tvTaskText: TextView = itemView.findViewById(R.id.tvTaskText)
        private val tvTimestamp: TextView = itemView.findViewById(R.id.tvTimestamp)
        private val btnDelete: ImageButton = itemView.findViewById(R.id.btnDeleteTask)

        fun bind(task: TaskItem) {
            tvTaskText.text = task.text

            val formattedDate = DateFormat.format("MMM dd, yyyy  h:mm a", Date(task.timestamp))
            tvTimestamp.text = formattedDate

            checkBox.setOnCheckedChangeListener(null)
            checkBox.isChecked = task.isCompleted

            updateStrikethrough(task.isCompleted)

            checkBox.setOnCheckedChangeListener { _, isChecked ->
                updateStrikethrough(isChecked)
                onTaskCheckChanged(task, isChecked)
            }

            btnDelete.setOnClickListener {
                onTaskDeleted(task)
            }
        }

        private fun updateStrikethrough(isCompleted: Boolean) {
            if (isCompleted) {
                tvTaskText.paintFlags = tvTaskText.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                tvTaskText.alpha = 0.5f
            } else {
                tvTaskText.paintFlags = tvTaskText.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                tvTaskText.alpha = 1.0f
            }
        }
    }

    class TaskDiffCallback : DiffUtil.ItemCallback<TaskItem>() {
        override fun areItemsTheSame(oldItem: TaskItem, newItem: TaskItem): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: TaskItem, newItem: TaskItem): Boolean {
            return oldItem == newItem
        }
    }
}
