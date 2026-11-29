package com.example.data.remote

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    GET("get"),
    LIST("list"),
    WRITE("write"),
}

data class FirestoreErrorInfo(
    val error: String,
    val operationType: String,
    val path: String?,
    val userId: String?,
    val providerIds: List<String>,
)

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): Nothing {
    val user = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providers = user?.providerData?.map { it.providerId } ?: emptyList()

    val payload = JSONObject().apply {
        put("error", exception.message ?: exception.toString())
        put("operationType", operationType.value)
        put("path", path ?: JSONObject.NULL)
        put(
            "authInfo",
            JSONObject().apply {
                put("userId", user?.uid ?: JSONObject.NULL)
                put("providerCount", providers.size)
                put("providers", JSONArray(providers))
            },
        )
    }

    Log.e("FirestoreError", "Firestore Error: $payload", exception)
    throw RuntimeException(exception.message ?: "Firestore ${operationType.value} failed", exception)
}
