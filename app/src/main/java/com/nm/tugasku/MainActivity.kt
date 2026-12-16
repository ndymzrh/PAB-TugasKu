package com.nm.tugasku

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class FilterType {
    ALL, PENDING, COMPLETED
}

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    private lateinit var tvUserEmail: TextView
    private lateinit var btnLogout: Button
    private lateinit var rvTasks: RecyclerView
    private lateinit var fabAddTask: FloatingActionButton
    private lateinit var progressBar: ProgressBar
    private lateinit var tvEmptyState: TextView
    private lateinit var chipGroupFilter: ChipGroup

    private lateinit var taskAdapter: TaskAdapter
    private val allTaskList = mutableListOf<Task>()
    private val displayedTaskList = mutableListOf<Task>()
    private var currentFilter: FilterType = FilterType.ALL
    private var tasksListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val currentUser = auth.currentUser
        if (currentUser == null) {
            navigateToLogin()
            return
        }

        initViews()
        tvUserEmail.text = currentUser.email ?: "User"

        setupRecyclerView()
        setupListeners()
        listenTasksRealtime(currentUser.uid)
    }

    private fun initViews() {
        tvUserEmail = findViewById(R.id.tvUserEmail)
        btnLogout = findViewById(R.id.btnLogout)
        rvTasks = findViewById(R.id.rvTasks)
        fabAddTask = findViewById(R.id.fabAddTask)
        progressBar = findViewById(R.id.progressBar)
        tvEmptyState = findViewById(R.id.tvEmptyState)
        chipGroupFilter = findViewById(R.id.chipGroupFilter)
    }

    private fun setupRecyclerView() {
        taskAdapter = TaskAdapter(
            taskList = displayedTaskList,
            onStatusToggle = { task, isDone ->
                updateTaskStatus(task, isDone)
            },
            onEditClick = { task ->
                showTaskDialog(task)
            },
            onDeleteClick = { task ->
                confirmDeleteTask(task)
            }
        )
        rvTasks.layoutManager = LinearLayoutManager(this)
        rvTasks.adapter = taskAdapter
    }

    private fun setupListeners() {
        btnLogout.setOnClickListener {
            auth.signOut()
            Toast.makeText(this, "Berhasil logout", Toast.LENGTH_SHORT).show()
            navigateToLogin()
        }

        fabAddTask.setOnClickListener {
            showTaskDialog(null)
        }

        chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            currentFilter = when {
                checkedIds.contains(R.id.chipFilterPending) -> FilterType.PENDING
                checkedIds.contains(R.id.chipFilterCompleted) -> FilterType.COMPLETED
                else -> FilterType.ALL
            }
            applyFilter()
        }
    }

    private fun listenTasksRealtime(userId: String) {
        progressBar.visibility = View.VISIBLE

        tasksListener = db.collection("tasks")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snapshot, error ->
                progressBar.visibility = View.GONE

                if (error != null) {
                    Log.e("FirestoreError", "Gagal memuat tugas", error)
                    Toast.makeText(this, "Gagal memuat data: ${error.message}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    allTaskList.clear()
                    for (doc in snapshot.documents) {
                        val task = doc.toObject(Task::class.java)
                        if (task != null) {
                            task.id = doc.id
                            if (doc.contains("isDone")) {
                                task.isDone = doc.getBoolean("isDone") ?: task.isDone
                            } else if (doc.contains("done")) {
                                task.isDone = doc.getBoolean("done") ?: task.isDone
                            }
                            allTaskList.add(task)
                        }
                    }

                    // Urutkan: tugas belum selesai di atas, lalu berdasarkan timestamp terbaru
                    allTaskList.sortWith(compareBy<Task> { it.isDone }.thenByDescending { it.timestamp })

                    applyFilter()
                }
            }
    }

    private fun applyFilter() {
        displayedTaskList.clear()
        when (currentFilter) {
            FilterType.ALL -> displayedTaskList.addAll(allTaskList)
            FilterType.PENDING -> displayedTaskList.addAll(allTaskList.filter { !it.isDone })
            FilterType.COMPLETED -> displayedTaskList.addAll(allTaskList.filter { it.isDone })
        }

        if (displayedTaskList.isEmpty()) {
            tvEmptyState.text = when (currentFilter) {
                FilterType.ALL -> "Belum ada tugas kuliah.\nKlik tombol + di bawah untuk menambahkan."
                FilterType.PENDING -> "Tidak ada tugas yang belum selesai."
                FilterType.COMPLETED -> "Belum ada tugas yang selesai."
            }
            tvEmptyState.visibility = View.VISIBLE
            rvTasks.visibility = View.GONE
        } else {
            tvEmptyState.visibility = View.GONE
            rvTasks.visibility = View.VISIBLE
        }

        taskAdapter.notifyDataSetChanged()
    }

    private fun showTaskDialog(taskToEdit: Task?) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_task, null)
        val tvDialogTitle = dialogView.findViewById<TextView>(R.id.tvDialogTitle)
        val etTaskTitle = dialogView.findViewById<TextInputEditText>(R.id.etTaskTitle)
        val etTaskCourse = dialogView.findViewById<TextInputEditText>(R.id.etTaskCourse)
        val etTaskDeadline = dialogView.findViewById<TextInputEditText>(R.id.etTaskDeadline)

        if (taskToEdit != null) {
            tvDialogTitle.text = "Edit Tugas"
            etTaskTitle.setText(taskToEdit.title)
            etTaskCourse.setText(taskToEdit.course)
            etTaskDeadline.setText(taskToEdit.deadline)
        } else {
            tvDialogTitle.text = "Tambah Tugas Baru"
        }

        val alertDialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setPositiveButton("Simpan", null)
            .setNegativeButton("Batal") { dialog, _ ->
                dialog.dismiss()
            }
            .create()

        alertDialog.setOnShowListener {
            val positiveButton = alertDialog.getButton(AlertDialog.BUTTON_POSITIVE)
            positiveButton.setOnClickListener {
                val title = etTaskTitle.text.toString().trim()
                val course = etTaskCourse.text.toString().trim()
                val deadline = etTaskDeadline.text.toString().trim()

                if (title.isEmpty()) {
                    etTaskTitle.error = "Judul tugas tidak boleh kosong"
                    return@setOnClickListener
                }

                if (taskToEdit != null) {
                    updateTask(taskToEdit.id, title, course, deadline)
                } else {
                    addNewTask(title, course, deadline)
                }
                alertDialog.dismiss()
            }
        }

        alertDialog.show()
    }

    private fun addNewTask(title: String, course: String, deadline: String) {
        val userId = auth.currentUser?.uid ?: return
        val docRef = db.collection("tasks").document()
        val formattedDate = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date())

        val newTask = Task(
            id = docRef.id,
            userId = userId,
            title = title,
            course = course,
            deadline = deadline,
            isDone = false,
            createdAt = formattedDate,
            timestamp = System.currentTimeMillis()
        )

        docRef.set(newTask)
            .addOnSuccessListener {
                Toast.makeText(this, "Tugas berhasil ditambahkan!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Gagal menambah tugas: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun updateTask(taskId: String, title: String, course: String, deadline: String) {
        val updates = mapOf(
            "title" to title,
            "course" to course,
            "deadline" to deadline
        )

        db.collection("tasks").document(taskId)
            .update(updates)
            .addOnSuccessListener {
                Toast.makeText(this, "Tugas berhasil diperbarui!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Gagal memperbarui tugas: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun updateTaskStatus(task: Task, isDone: Boolean) {
        val updates = mapOf(
            "isDone" to isDone,
            "done" to isDone
        )
        db.collection("tasks").document(task.id)
            .update(updates)
            .addOnSuccessListener {
                val statusMsg = if (isDone) "Tugas selesai!" else "Tugas ditandai belum selesai"
                Toast.makeText(this, statusMsg, Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Gagal mengubah status: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun confirmDeleteTask(task: Task) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Tugas")
            .setMessage("Apakah Anda yakin ingin menghapus tugas '${task.title}'?")
            .setPositiveButton("Hapus") { _, _ ->
                deleteTask(task.id)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun deleteTask(taskId: String) {
        db.collection("tasks").document(taskId)
            .delete()
            .addOnSuccessListener {
                Toast.makeText(this, "Tugas berhasil dihapus!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Gagal menghapus tugas: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun navigateToLogin() {
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        tasksListener?.remove()
    }
}
