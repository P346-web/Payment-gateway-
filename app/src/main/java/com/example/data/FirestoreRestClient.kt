package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.R
import com.example.model.AuthSession
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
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

class FirestoreRestException(message: String, val code: Int = 0) : Exception(message)

class FirestoreRestClient(private val context: Context) {
  private val apiKey: String = context.getString(R.string.firebase_api_key)
  private val projectId: String = context.getString(R.string.firebase_project_id)
  private val imgbbKey: String = context.getString(R.string.imgbb_api_key)

  private val dispatcher =
    Dispatcher().apply {
      maxRequests = 40
      maxRequestsPerHost = 20
    }

  private val client =
    OkHttpClient.Builder()
      .dispatcher(dispatcher)
      .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .retryOnConnectionFailure(true)
      .build()
  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  private val firestoreBaseUrl =
    "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents"
  private val fullDbPrefix = "projects/$projectId/databases/(default)/documents"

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
          .url("https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=$apiKey")
          .post(payload.toString().toRequestBody(jsonMediaType))
          .build()
      val json = executeJson(req)
      parseAuthResponse(json, email)
    }

  suspend fun signUpWithPassword(email: String, password: String): AuthSession =
    withContext(Dispatchers.IO) {
      val payload =
        JSONObject().apply {
          put("email", email)
          put("password", password)
          put("returnSecureToken", true)
        }
      val req =
        Request.Builder()
          .url("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=$apiKey")
          .post(payload.toString().toRequestBody(jsonMediaType))
          .build()
      val json = executeJson(req)
      parseAuthResponse(json, email)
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
          .url("https://securetoken.googleapis.com/v1/token?key=$apiKey")
          .post(body)
          .build()
      val json = executeJson(req)
      val expiresIn = json.optString("expires_in", "3600").toLongOrNull() ?: 3600L
      AuthSession(
        uid = json.getString("user_id"),
        email = currentEmail,
        idToken = json.getString("id_token"),
        refreshToken = json.getString("refresh_token"),
        expiresAtMillis = System.currentTimeMillis() + (expiresIn * 1000L) - 60_000L,
      )
    }

  suspend fun updatePassword(
    idToken: String,
    email: String,
    newPassword: String,
    fallbackRefreshToken: String = "",
  ): AuthSession =
    withContext(Dispatchers.IO) {
      val payload =
        JSONObject().apply {
          put("idToken", idToken)
          put("password", newPassword)
          put("returnSecureToken", true)
        }
      val req =
        Request.Builder()
          .url("https://identitytoolkit.googleapis.com/v1/accounts:update?key=$apiKey")
          .post(payload.toString().toRequestBody(jsonMediaType))
          .build()
      val json = executeJson(req)
      parseAuthResponse(json, email, fallbackRefreshToken)
    }

  private fun parseAuthResponse(
    json: JSONObject,
    fallbackEmail: String,
    fallbackRefreshToken: String = "",
  ): AuthSession {
    val expiresIn = json.optString("expiresIn", "3600").toLongOrNull() ?: 3600L
    return AuthSession(
      uid = json.getString("localId"),
      email = json.optString("email", fallbackEmail),
      idToken = json.getString("idToken"),
      refreshToken = json.optString("refreshToken", fallbackRefreshToken).ifBlank { fallbackRefreshToken },
      expiresAtMillis = System.currentTimeMillis() + (expiresIn * 1000L) - 60_000L,
    )
  }

  suspend fun getDocument(path: String, idToken: String? = null): FirestoreDoc? =
    withContext(Dispatchers.IO) {
      val reqBuilder = Request.Builder().url("$firestoreBaseUrl/$path").get()
      if (!idToken.isNullOrBlank()) reqBuilder.header("Authorization", "Bearer $idToken")
      client.newCall(reqBuilder.build()).execute().use { resp ->
        val bodyStr = resp.body?.string().orEmpty()
        if (resp.code == 404) return@withContext null
        if (!resp.isSuccessful) {
          throw FirestoreRestException(extractErrorMessage(bodyStr, resp.code), resp.code)
        }
        val json = JSONObject(bodyStr)
        parseDocumentJson(json)
      }
    }

  suspend fun listCollection(
    collectionPath: String,
    idToken: String? = null,
    pageSize: Int = 100,
  ): List<FirestoreDoc> =
    withContext(Dispatchers.IO) {
      val allDocs = mutableListOf<FirestoreDoc>()
      var pageToken: String? = null
      var guard = 0
      do {
        val urlBuilder =
          "$firestoreBaseUrl/$collectionPath"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("pageSize", pageSize.toString())
        if (!pageToken.isNullOrBlank()) {
          urlBuilder.addQueryParameter("pageToken", pageToken)
        }
        val reqBuilder = Request.Builder().url(urlBuilder.build()).get()
        if (!idToken.isNullOrBlank()) reqBuilder.header("Authorization", "Bearer $idToken")
        client.newCall(reqBuilder.build()).execute().use { resp ->
          val bodyStr = resp.body?.string().orEmpty()
          if (resp.code == 404) return@withContext allDocs
          if (!resp.isSuccessful) {
            throw FirestoreRestException(extractErrorMessage(bodyStr, resp.code), resp.code)
          }
          val json = JSONObject(bodyStr)
          val docsArray = json.optJSONArray("documents")
          if (docsArray != null) {
            for (i in 0 until docsArray.length()) {
              allDocs.add(parseDocumentJson(docsArray.getJSONObject(i)))
            }
          }
          pageToken = json.optString("nextPageToken", "").takeIf { it.isNotBlank() }
        }
        guard++
      } while (pageToken != null && guard < 10)
      allDocs
    }

  suspend fun runQuery(
    collectionId: String,
    parentDocPath: String? = null,
    whereField: String? = null,
    whereValue: Any? = null,
    whereOp: String = "EQUAL",
    whereField2: String? = null,
    whereValue2: Any? = null,
    whereOp2: String = "EQUAL",
    orderByField: String? = null,
    descending: Boolean = false,
    limit: Int? = null,
    idToken: String? = null,
  ): List<FirestoreDoc> =
    withContext(Dispatchers.IO) {
      val structuredQuery = JSONObject()
      structuredQuery.put("from", JSONArray().put(JSONObject().put("collectionId", collectionId)))

      val filters = mutableListOf<JSONObject>()
      if (whereField != null) {
        filters.add(buildFieldFilter(whereField, whereOp, whereValue))
      }
      if (whereField2 != null) {
        filters.add(buildFieldFilter(whereField2, whereOp2, whereValue2))
      }
      if (filters.size == 1) {
        structuredQuery.put("where", filters[0])
      } else if (filters.size > 1) {
        structuredQuery.put(
          "where",
          JSONObject()
            .put(
              "compositeFilter",
              JSONObject()
                .put("op", "AND")
                .put("filters", JSONArray().apply { filters.forEach { put(it) } }),
            ),
        )
      }

      if (orderByField != null) {
        val dir = if (descending) "DESCENDING" else "ASCENDING"
        structuredQuery.put(
          "orderBy",
          JSONArray()
            .put(
              JSONObject()
                .put("field", JSONObject().put("fieldPath", orderByField))
                .put("direction", dir),
            ),
        )
      }

      if (limit != null) {
        structuredQuery.put("limit", limit)
      }

      val targetUrl =
        if (parentDocPath.isNullOrBlank()) "$firestoreBaseUrl:runQuery"
        else "$firestoreBaseUrl/$parentDocPath:runQuery"
      val payload = JSONObject().put("structuredQuery", structuredQuery)
      val reqBuilder =
        Request.Builder()
          .url(targetUrl)
          .post(payload.toString().toRequestBody(jsonMediaType))
      if (!idToken.isNullOrBlank()) reqBuilder.header("Authorization", "Bearer $idToken")

      client.newCall(reqBuilder.build()).execute().use { resp ->
        val bodyStr = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          throw FirestoreRestException(extractErrorMessage(bodyStr, resp.code), resp.code)
        }
        val arr = JSONArray(bodyStr)
        buildList {
          for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val docObj = item.optJSONObject("document") ?: continue
            add(parseDocumentJson(docObj))
          }
        }
      }
    }

  private fun buildFieldFilter(field: String, op: String, value: Any?): JSONObject {
    return JSONObject()
      .put(
        "fieldFilter",
        JSONObject()
          .put("field", JSONObject().put("fieldPath", field))
          .put("op", op)
          .put("value", encodeValue(value)),
      )
  }

  suspend fun createDocument(
    collectionPath: String,
    fields: Map<String, Any?>,
    documentId: String? = null,
    idToken: String,
  ): FirestoreDoc =
    withContext(Dispatchers.IO) {
      val builder = "$firestoreBaseUrl/$collectionPath".toHttpUrl().newBuilder()
      if (!documentId.isNullOrBlank()) {
        builder.addQueryParameter("documentId", documentId)
      }
      val payload = JSONObject().put("fields", encodeFields(fields))
      val req =
        Request.Builder()
          .url(builder.build())
          .header("Authorization", "Bearer $idToken")
          .post(payload.toString().toRequestBody(jsonMediaType))
          .build()
      val json = executeJson(req)
      parseDocumentJson(json)
    }

  suspend fun patchDocument(
    docPath: String,
    fields: Map<String, Any?>,
    updateMaskPaths: List<String>,
    idToken: String,
  ): FirestoreDoc =
    withContext(Dispatchers.IO) {
      val builder = "$firestoreBaseUrl/$docPath".toHttpUrl().newBuilder()
      updateMaskPaths.forEach { path -> builder.addQueryParameter("updateMask.fieldPaths", path) }
      val nestedFields = expandDotPaths(fields)
      val payload = JSONObject().put("fields", encodeFields(nestedFields))
      val req =
        Request.Builder()
          .url(builder.build())
          .header("Authorization", "Bearer $idToken")
          .patch(payload.toString().toRequestBody(jsonMediaType))
          .build()
      val json = executeJson(req)
      parseDocumentJson(json)
    }

  suspend fun incrementFields(
    docPath: String,
    increments: Map<String, Number>,
    idToken: String,
  ) =
    withContext(Dispatchers.IO) {
      val transforms = JSONArray()
      increments.forEach { (fieldPath, delta) ->
        val numVal =
          if (delta is Double || delta is Float) {
            JSONObject().put("doubleValue", delta.toDouble())
          } else {
            JSONObject().put("integerValue", delta.toLong().toString())
          }
        transforms.put(
          JSONObject()
            .put("fieldPath", fieldPath)
            .put("increment", numVal),
        )
      }
      val writeObj =
        JSONObject()
          .put(
            "transform",
            JSONObject()
              .put("document", "$fullDbPrefix/$docPath")
              .put("fieldTransforms", transforms),
          )
      val payload = JSONObject().put("writes", JSONArray().put(writeObj))
      val req =
        Request.Builder()
          .url("$firestoreBaseUrl:commit")
          .header("Authorization", "Bearer $idToken")
          .post(payload.toString().toRequestBody(jsonMediaType))
          .build()
      executeJson(req)
    }

  suspend fun uploadImageToImgBb(imageUri: Uri): String =
    withContext(Dispatchers.IO) {
      val bytes =
        context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
          ?: throw IOException("Unable to read selected image")
      val fileName = resolveFileName(imageUri) ?: "upload.jpg"
      val body =
        MultipartBody.Builder()
          .setType(MultipartBody.FORM)
          .addFormDataPart(
            "image",
            fileName,
            bytes.toRequestBody("image/*".toMediaType()),
          )
          .build()
      val req =
        Request.Builder()
          .url("https://api.imgbb.com/1/upload?key=$imgbbKey")
          .post(body)
          .build()
      val json = executeJson(req)
      if (!json.optBoolean("success", false)) {
        throw IOException("Image upload failed")
      }
      json.getJSONObject("data").getString("url")
    }

  private fun resolveFileName(uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) return cursor.getString(idx)
        }
      }
    return null
  }

  suspend fun postGatewayJson(
    baseUrl: String,
    path: String,
    payload: Map<String, Any?>,
    idToken: String,
  ): JSONObject =
    withContext(Dispatchers.IO) {
      val validatedBase = validateHttpsGatewayUrl(baseUrl)
      val bodyJson = JSONObject()
      payload.forEach { (k, v) -> bodyJson.put(k, v) }
      val req =
        Request.Builder()
          .url("$validatedBase$path")
          .header("Authorization", "Bearer $idToken")
          .post(bodyJson.toString().toRequestBody(jsonMediaType))
          .build()
      executeGatewayJson(req)
    }

  suspend fun getGatewayJson(
    baseUrl: String,
    path: String,
    queryParams: Map<String, String>,
    idToken: String,
  ): JSONObject =
    withContext(Dispatchers.IO) {
      val validatedBase = validateHttpsGatewayUrl(baseUrl)
      val builder = "$validatedBase$path".toHttpUrl().newBuilder()
      queryParams.forEach { (k, v) -> builder.addQueryParameter(k, v) }
      val req =
        Request.Builder()
          .url(builder.build())
          .header("Authorization", "Bearer $idToken")
          .get()
          .build()
      executeGatewayJson(req)
    }

  private fun validateHttpsGatewayUrl(raw: String): String {
    val trimmed = raw.trim().trimEnd('/')
    val httpUrl = trimmed.toHttpUrl()
    require(httpUrl.scheme == "https") { "Gateway URL must use HTTPS" }
    val host = httpUrl.host.lowercase(Locale.US)
    require(
      host != "localhost" &&
        host != "127.0.0.1" &&
        host != "::1" &&
        !host.startsWith("10.") &&
        !host.startsWith("192.168.") &&
        !host.startsWith("169.254.") &&
        !Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(host),
    ) {
      "Invalid gateway host"
    }
    return trimmed
  }

  private fun executeGatewayJson(req: Request): JSONObject {
    client.newCall(req).execute().use { resp ->
      val bodyStr = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        val msg =
          try {
            val obj = JSONObject(bodyStr)
            obj.optString("error").takeIf { it.isNotBlank() }
              ?: obj.optString("message").takeIf { it.isNotBlank() }
              ?: "Gateway error (${resp.code})"
          } catch (_: Exception) {
            "Gateway error (${resp.code})"
          }
        throw FirestoreRestException(msg, resp.code)
      }
      return if (bodyStr.isBlank()) JSONObject() else JSONObject(bodyStr)
    }
  }

  private fun executeJson(req: Request): JSONObject {
    client.newCall(req).execute().use { resp ->
      val bodyStr = resp.body?.string().orEmpty()
      if (!resp.isSuccessful) {
        throw FirestoreRestException(extractErrorMessage(bodyStr, resp.code), resp.code)
      }
      return if (bodyStr.isBlank()) JSONObject() else JSONObject(bodyStr)
    }
  }

  private fun extractErrorMessage(body: String, statusCode: Int): String {
    return try {
      val obj = JSONObject(body)
      val err = obj.optJSONObject("error")
      err?.optString("message")?.takeIf { it.isNotBlank() } ?: "Request failed ($statusCode)"
    } catch (_: Exception) {
      "Request failed ($statusCode)"
    }
  }

  private fun parseDocumentJson(json: JSONObject): FirestoreDoc {
    val fullName = json.optString("name", "")
    val id = fullName.substringAfterLast('/')
    val fieldsObj = json.optJSONObject("fields")
    val map = if (fieldsObj != null) decodeFields(fieldsObj) else emptyMap()
    return FirestoreDoc(id = id, data = map)
  }

  private fun decodeFields(fields: JSONObject): Map<String, Any?> {
    val result = mutableMapOf<String, Any?>()
    val keys = fields.keys()
    while (keys.hasNext()) {
      val key = keys.next()
      result[key] = decodeValue(fields.getJSONObject(key))
    }
    return result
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
        val mapObj = v.getJSONObject("mapValue").optJSONObject("fields")
        if (mapObj != null) decodeFields(mapObj) else emptyMap<String, Any?>()
      }
      v.has("arrayValue") -> {
        val arr = v.getJSONObject("arrayValue").optJSONArray("values")
        if (arr == null) emptyList<Any?>()
        else {
          buildList {
            for (i in 0 until arr.length()) {
              add(decodeValue(arr.getJSONObject(i)))
            }
          }
        }
      }
      else -> null
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun expandDotPaths(fields: Map<String, Any?>): Map<String, Any?> {
    val root = mutableMapOf<String, Any?>()
    fields.forEach { (rawKey, value) ->
      if (!rawKey.contains('.')) {
        root[rawKey] = value
      } else {
        val parts = rawKey.split('.')
        var current = root
        for (i in 0 until parts.lastIndex) {
          val segment = parts[i]
          val existing = current[segment]
          val child =
            if (existing is MutableMap<*, *>) {
              existing as MutableMap<String, Any?>
            } else {
              mutableMapOf<String, Any?>().also { current[segment] = it }
            }
          current = child
        }
        current[parts.last()] = value
      }
    }
    return root
  }

  private fun encodeFields(map: Map<String, Any?>): JSONObject {
    val obj = JSONObject()
    map.forEach { (k, v) -> obj.put(k, encodeValue(v)) }
    return obj
  }

  private fun encodeValue(value: Any?): JSONObject {
    return when (value) {
      null -> JSONObject().put("nullValue", JSONObject.NULL)
      is TimestampValue -> JSONObject().put("timestampValue", value.isoUtc)
      is Date -> JSONObject().put("timestampValue", formatIsoUtc(value.time))
      is Boolean -> JSONObject().put("booleanValue", value)
      is Int -> JSONObject().put("integerValue", value.toString())
      is Long -> JSONObject().put("integerValue", value.toString())
      is Float -> JSONObject().put("doubleValue", value.toDouble())
      is Double -> JSONObject().put("doubleValue", value)
      is String -> JSONObject().put("stringValue", value)
      is List<*> -> {
        val arr = JSONArray()
        value.forEach { arr.put(encodeValue(it)) }
        JSONObject().put("arrayValue", JSONObject().put("values", arr))
      }
      is Map<*, *> -> {
        val typed = mutableMapOf<String, Any?>()
        value.forEach { (k, v) -> if (k is String) typed[k] = v }
        JSONObject().put("mapValue", JSONObject().put("fields", encodeFields(typed)))
      }
      else -> JSONObject().put("stringValue", value.toString())
    }
  }

  companion object {
    fun formatIsoUtc(millis: Long): String {
      val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
      sdf.timeZone = TimeZone.getTimeZone("UTC")
      return sdf.format(Date(millis))
    }

    fun nowTimestamp(): TimestampValue = TimestampValue(formatIsoUtc(System.currentTimeMillis()))
  }
}
