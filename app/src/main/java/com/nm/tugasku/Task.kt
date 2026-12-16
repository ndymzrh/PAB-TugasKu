package com.nm.tugasku

import com.google.firebase.firestore.PropertyName

data class Task(
    var id: String = "",
    var userId: String = "",
    var title: String = "",
    var course: String = "",
    var deadline: String = "",
    @get:PropertyName("isDone") @set:PropertyName("isDone") var isDone: Boolean = false,
    var createdAt: String = "",
    var timestamp: Long = System.currentTimeMillis()
)
