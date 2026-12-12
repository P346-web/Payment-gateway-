package com.okwin.gateway.data

import android.content.Context
import com.okwin.gateway.R
import com.okwin.gateway.model.AuthSession
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class FirestoreDoc(
  val id: String,
  val data: Map<String, Any?>,
)

data class TimestampValue(val isoUtc: String)

class GatewayRestException(message: String, val code: Int = 0) : Exception(message)

class GatewayRestClient(private val context: Context) {
  private val defaultApiKey: String = context.getString(R.string.firebase_api_key)
  private val defaultProjectId: String = context.getString(R.string.firebase_project_id)

  @Volatile private var customProjectId: String = ""
  @Volatile private var customApiKey: String = ""

  private val client =
    OkHttpClient.Builder()
      .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .writeTimeout(20, TimeUnit.SECONDS)
      .retryOnConnectionFailure(true)
      .build()
  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  fun defaultProjectId(): String = defaultProjectId

  fun activeProjectId(): String = customProjectId.ifBlank { defaultProjectId }

  fun activeApiKey(): String = customApiKey.ifBlank { defaultApiKey }

  fun configureTarget(projectId: String, apiKey: String) {
    val cleanProject = projectId.trim()
    val cleanKey = apiKey.trim()
    if (cleanProject.isBlank() && cleanKey.isBlank()) {
      customProjectId = ""
      customApiKey = ""
      return
    }
    require(isValidFirebaseProjectId(cleanProject)) {
      "Invalid Firebase Project ID (lowercase letters, digits, hyphens; 6-30 chars)."
    }
    require(isValidFirebaseApiKey(cleanKey)) {
      "Invalid Firebase Web API Key format."
    }
    customProjectId = cleanProject
    customApiKey = cleanKey
  }

  private fun firestoreBaseUrl(): String =
    "https://firestore.googleapis.com/v1/projects/${activeProjectId()}/databases/(default)/documents"

  private fun fullDbPrefix(): String =
    "projects/${activeProjectId()}/databases/(default)/documents"

  suspend fun signInWithPassword(email: String, password: String): AuthSession =
    withContext(Dispatchers.IO) {
      val payload =
        JSONObject().apply {
          put("email", email)
          put("password", password)
          put("returnSecureToken", true)
        }
      val req =
        Request.Builder()
          .url("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=${activeApiKey()}")
          .post(payload.toString().toRequestBody(jsonMediaType))
          .build()
      parseAuthResponse(executeJson(req), email)
    }

  suspend fun refreshIdToken(refreshToken: String, currentEmail: String): AuthSession =
    withContext(Dispatchers.IO) {
      val body =
        FormBody.Builder()
          .add("grant_type", "refresh_token")
          .add("refresh_token", refreshToken)
          .build()
      val req =
        Request.Builder()
          .url("https://securetoken.googleapis.com/v1/token?key=${activeApiKey()}")
          .post(body)
          .build()
      val json = executeJson(req)
      val expiresIn = json.optString("expires_in", "3600").toLongOrNull() ?: 3600L
      AuthSession(
        uid = json.optString("user_id", ""),
        email = currentEmail,
        idToken = json.optString("id_token", ""),
        refreshToken = json.optString("refresh_token", refreshToken),
        expiresAtMillis = System.currentTimeMillis() + (expiresIn - 60L) * 1000L,
      )
    }

  suspend fun getDocument(path: String, idToken: String? = null): FirestoreDoc? =
    withContext(Dispatchers.IO) {
      val builder = Request.Builder().url("${firestoreBaseUrl()}/${path.trimStart('/')}")
      if (!idToken.isNullOrBlank()) builder.header("Authorization", "Bearer $idToken")
      val req = builder.get().build()
      try {
        parseFirestoreDoc(executeJson(req))
      } catch (e: GatewayRestException) {
        if (e.code == 404) null else throw e
      }
    }

  suspend fun listCollection(
    collectionPath: String,
    idToken: String? = null,
    pageSize: Int = 100,
    orderBy: String? = null,
  ): List<FirestoreDoc> =
    withContext(Dispatchers.IO) {
      val base =
        "${firestoreBaseUrl()}/${collectionPath.trimStart('/')}"
          .toHttpUrlOrNull()
          ?.newBuilder()
          ?.addQueryParameter("pageSize", pageSize.toString())
          ?.apply { if (!orderBy.isNullOrBlank()) addQueryParameter("orderBy", orderBy) }
          ?.build()
          ?: throw GatewayRestException("Invalid collection URL")
      val builder = Request.Builder().url(base)
      if (!idToken.isNullOrBlank()) builder.header("Authorization", "Bearer $idToken")
      val json = executeJson(builder.get().build())
      val docs = json.optJSONArray("documents") ?: return@withContext emptyList()
      buildList {
        for (i in 0 until docs.length()) {
          add(parseFirestoreDoc(docs.getJSONObject(i)))
        }
      }
    }

  suspend fun runQuery(
    collectionId: String,
    whereField: String? = null,
    whereValue: Any? = null,
    limit: Int = 50,
    idToken: String? = null,
  ): List<FirestoreDoc> =
    withContext(Dispatchers.IO) {
      val structuredQuery =
        JSONObject().apply {
          put("from", JSONArray().put(JSONObject().put("collectionId", collectionId)))
          if (whereField != null && whereValue != null) {
            put(
              "where",
              JSONObject().put(
                "fieldFilter",
                JSONObject().apply {
                  put("field", JSONObject().put("fieldPath", whereField))
                  put("op", "EQUAL")
                  put("value", encodeValue(whereValue))
                },
              ),
            )
          }
          put("limit", limit)
        }
      val body = JSONObject().put("structuredQuery", structuredQuery)
      val builder =
        Request.Builder()
          .url("${firestoreBaseUrl()}:runQuery")
          .post(body.toString().toRequestBody(jsonMediaType))
      if (!idToken.isNullOrBlank()) builder.header("Authorization", "Bearer $idToken")
      val raw = executeRaw(builder.build())
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val docObj = arr.getJSONObject(i).optJSONObject("document") ?: continue
          add(parseFirestoreDoc(docObj))
        }
      }
    }

  suspend fun createDocument(
    collectionPath: String,
    fields: Map<String, Any?>,
    documentId: String? = null,
    idToken: String,
  ): FirestoreDoc =
    withContext(Dispatchers.IO) {
      val base =
        "${firestoreBaseUrl()}/${collectionPath.trimStart('/')}"
          .toHttpUrlOrNull()
          ?.newBuilder()
          ?.apply { if (!documentId.isNullOrBlank()) addQueryParameter("documentId", documentId) }
          ?.build()
          ?: throw GatewayRestException("Invalid document path")
      val payload = JSONObject().put("fields", encodeFieldsMap(fields))
      val req =
        Request.Builder()
          .url(base)
          .header("Authorization", "Bearer $idToken")
          .post(payload.toString().toRequestBody(jsonMediaType))
          .build()
      parseFirestoreDoc(executeJson(req))
    }

  suspend fun patchDocument(
    path: String,
    fields: Map<String, Any?>,
    updateMaskFields: List<String>? = null,
    idToken: String,
  ): FirestoreDoc =
    withContext(Dispatchers.IO) {
      val base =
        "${firestoreBaseUrl()}/${path.trimStart('/')}"
          .toHttpUrlOrNull()
          ?.newBuilder()
          ?.apply {
            updateMaskFields?.forEach { field ->
              addQueryParameter("updateMask.fieldPaths", field)
            }
          }
          ?.build()
          ?: throw GatewayRestException("Invalid patch path")
      val payload = JSONObject().put("fields", encodeFieldsMap(fields))
      val req =
        Request.Builder()
          .url(base)
          .header("Authorization", "Bearer $idToken")
          .patch(payload.toString().toRequestBody(jsonMediaType))
          .build()
      parseFirestoreDoc(executeJson(req))
    }

  suspend fun incrementFields(
    documentPath: String,
    increments: Map<String, Number>,
    idToken: String,
  ) =
    withContext(Dispatchers.IO) {
      val transforms = JSONArray()
      increments.forEach { (field, delta) ->
        transforms.put(
          JSONObject().apply {
            put("fieldPath", field)
            put("increment", encodeValue(delta))
          },
        )
      }
      val write =
        JSONObject().apply {
          put(
            "transform",
            JSONObject().apply {
              put("document", "${fullDbPrefix()}/${documentPath.trimStart('/')}")
              put("fieldTransforms", transforms)
            },
          )
        }
      val body = JSONObject().put("writes", JSONArray().put(write))
      val req =
        Request.Builder()
          .url("${firestoreBaseUrl()}:commit")
          .header("Authorization", "Bearer $idToken")
          .post(body.toString().toRequestBody(jsonMediaType))
          .build()
      executeJson(req)
    }

  suspend fun postWebhookAlert(
    webhookUrl: String,
    webhookSecret: String,
    payload: Map<String, Any?>,
  ) =
    withContext(Dispatchers.IO) {
      val parsed =
        webhookUrl.trim().toHttpUrlOrNull()
          ?: throw GatewayRestException("Invalid webhook URL")
      if (parsed.scheme != "https") {
        throw GatewayRestException("Webhook URL must use https://")
      }
      val jsonObj = JSONObject()
      payload.forEach { (k, v) -> jsonObj.put(k, v) }
      val req =
        Request.Builder()
          .url(parsed)
          .header("x-webhook-secret", webhookSecret)
          .post(jsonObj.toString().toRequestBody(jsonMediaType))
          .build()
      executeJson(req)
    }

  private fun executeJson(req: Request): JSONObject = JSONObject(executeRaw(req))

  private fun executeRaw(req: Request): String {
    val resp =
      try {
        client.newCall(req).execute()
      } catch (e: IOException) {
        throw GatewayRestException("Network error: ${e.message ?: "Check internet"}", 0)
      }
    resp.use { response ->
      val bodyText = response.body?.string().orEmpty()
      if (!response.isSuccessful) {
        val friendly = parseErrorMessage(bodyText) ?: "Request failed (${response.code})"
        throw GatewayRestException(friendly, response.code)
      }
      return bodyText.ifBlank { "{}" }
    }
  }

  private fun parseErrorMessage(raw: String): String? {
    return runCatching {
      val obj = JSONObject(raw)
      obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        ?: obj.optString("error").takeIf { it.isNotBlank() }
    }.getOrNull()
  }

  private fun parseAuthResponse(json: JSONObject, fallbackEmail: String): AuthSession {
    val expiresIn = json.optString("expiresIn", "3600").toLongOrNull() ?: 3600L
    return AuthSession(
      uid = json.optString("localId", ""),
      email = json.optString("email", fallbackEmail),
      idToken = json.optString("idToken", ""),
      refreshToken = json.optString("refreshToken", ""),
      expiresAtMillis = System.currentTimeMillis() + (expiresIn - 60L) * 1000L,
    )
  }

  private fun parseFirestoreDoc(json: JSONObject): FirestoreDoc {
    val fullName = json.optString("name", "")
    val docId = fullName.substringAfterLast('/')
    val fieldsObj = json.optJSONObject("fields") ?: JSONObject()
    val map = decodeFieldsObject(fieldsObj)
    return FirestoreDoc(id = docId, data = map)
  }

  private fun decodeFieldsObject(fieldsObj: JSONObject): Map<String, Any?> {
    val out = LinkedHashMap<String, Any?>()
    val keys = fieldsObj.keys()
    while (keys.hasNext()) {
      val key = keys.next()
      out[key] = decodeValue(fieldsObj.getJSONObject(key))
    }
    return out
  }

  private fun decodeValue(v: JSONObject): Any? {
    return when {
      v.has("stringValue") -> v.getString("stringValue")
      v.has("integerValue") -> v.getString("integerValue").toLongOrNull() ?: 0L
      v.has("doubleValue") -> v.getDouble("doubleValue")
      v.has("booleanValue") -> v.getBoolean("booleanValue")
      v.has("timestampValue") -> TimestampValue(v.getString("timestampValue"))
      v.has("nullValue") -> null
      v.has("mapValue") -> {
        val m = v.optJSONObject("mapValue")?.optJSONObject("fields") ?: JSONObject()
        decodeFieldsObject(m)
      }
      v.has("arrayValue") -> {
        val arr = v.optJSONObject("arrayValue")?.optJSONArray("values") ?: JSONArray()
        buildList {
          for (i in 0 until arr.length()) add(decodeValue(arr.getJSONObject(i)))
        }
      }
      else -> null
    }
  }

  private fun encodeFieldsMap(map: Map<String, Any?>): JSONObject {
    val obj = JSONObject()
    map.forEach { (k, v) -> obj.put(k, encodeValue(v)) }
    return obj
  }

  private fun encodeValue(value: Any?): JSONObject {
    return JSONObject().apply {
      when (value) {
        null -> put("nullValue", JSONObject.NULL)
        is TimestampValue -> put("timestampValue", value.isoUtc)
        is String -> put("stringValue", value)
        is Boolean -> put("booleanValue", value)
        is Int -> put("integerValue", value.toString())
        is Long -> put("integerValue", value.toString())
        is Double -> put("doubleValue", value)
        is Float -> put("doubleValue", value.toDouble())
        is Map<*, *> -> {
          val nested = JSONObject()
          value.forEach { (mk, mv) ->
            if (mk != null) nested.put(mk.toString(), encodeValue(mv))
          }
          put("mapValue", JSONObject().put("fields", nested))
        }
        is List<*> -> {
          val arr = JSONArray()
          value.forEach { item -> arr.put(encodeValue(item)) }
          put("arrayValue", JSONObject().put("values", arr))
        }
        else -> put("stringValue", value.toString())
      }
    }
  }

  companion object {
    private val PROJECT_ID_REGEX = Regex("^[a-z][a-z0-9-]{4,29}$")
    private val API_KEY_REGEX = Regex("^[A-Za-z0-9_-]{20,80}$")

    fun isValidFirebaseProjectId(projectId: String): Boolean =
      PROJECT_ID_REGEX.matches(projectId.trim())

    fun isValidFirebaseApiKey(apiKey: String): Boolean =
      API_KEY_REGEX.matches(apiKey.trim())

    fun nowTimestamp(): TimestampValue = TimestampValue(formatIsoUtc(System.currentTimeMillis()))

    fun formatIsoUtc(millis: Long): String {
      val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
      sdf.timeZone = TimeZone.getTimeZone("UTC")
      return sdf.format(Date(millis))
    }
  }
}
