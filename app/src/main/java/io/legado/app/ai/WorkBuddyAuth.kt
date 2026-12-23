package io.legado.app.ai

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * WorkBuddy 账号通道。
 *
 * 协议取自上游 Reading NG：先向 `/v2/plugin/auth/state?platform=CLI` 申请一次性 state 与
 * 授权地址，唤起浏览器完成登录，再轮询 `/v2/plugin/auth/token` 取得 access/refresh token。
 * 与 OpenAI 兼容端点的差别只在鉴权头、聊天路径与 SSE 中的 `code` 字段校验。
 */
object WorkBuddyAuth {

    const val API = "https://copilot.tencent.com"
    const val CHAT_PATH = "/v2/chat/completions"
    private const val MODELS_PATH = "/console/enterprises/personal/models"
    private const val LOGIN_TIMEOUT_SECONDS = 300L
    private const val LOGIN_PENDING_CODE = 11217
    private const val INVALID_REFRESH_CODE = 12153
    private const val MAX_RESPONSE_BYTES = 1024L * 1024
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    class AuthException(
        message: String,
        val status: Int? = null,
        val providerCode: Int? = null,
    ) : IOException(message)

    private val accountLock = Mutex()
    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    fun account(): AiWorkBuddyAccount? = AiConfigStore.workBuddyAccount()

    fun hasCredentials(): Boolean = account()?.reauthorizationRequired == false

    suspend fun signIn(openBrowser: (String) -> Unit): AiWorkBuddyAccount = withContext(IO) {
        val stateReply = readJson(
            request("/v2/plugin/auth/state?platform=CLI")
                .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                .build(),
        ).requireData()
        val state = stateReply.text("state") ?: throw AuthException("登录响应缺少 state")
        val authUrl = stateReply.text("authUrl")?.toHttpUrlOrNull()
            ?.takeIf { it.isSafeWorkBuddyEndpoint() }
            ?: throw AuthException("登录地址不合法")
        val ttl = stateReply.long("expiresIn")?.takeIf { it > 0 }
            ?.coerceAtMost(LOGIN_TIMEOUT_SECONDS) ?: LOGIN_TIMEOUT_SECONDS
        val deadline = TimeSource.Monotonic.markNow() + ttl.seconds
        withContext(Main) { openBrowser(authUrl.toString()) }

        val tokenRequest = stateRequest("/v2/plugin/auth/token", state).build()
        while (!deadline.hasPassedNow()) {
            val reply = readJson(tokenRequest)
            if (reply.code() == LOGIN_PENDING_CODE) {
                delay(2500)
                continue
            }
            val tokens = reply.requireData()
            val accessToken = tokens.token("accessToken")
            val refreshToken = tokens.token("refreshToken")
            val profile = readJson(
                stateRequest("/v2/plugin/login/account", state)
                    .header("Authorization", "Bearer $accessToken")
                    .build(),
            ).requireData()
            val signed = AiWorkBuddyAccount(
                id = UUID.randomUUID().toString(),
                nickname = profile.text("nickname"),
                uid = profile.safeHeader("uid"),
                enterpriseId = profile.safeHeader("enterpriseId"),
                domain = tokens.domain(),
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAt = tokens.expiration(System.currentTimeMillis() / 1000L),
            )
            accountLock.withLock { withContext(IO) { AiConfigStore.saveWorkBuddyAccount(signed) } }
            return@withContext signed
        }
        throw AuthException("登录超时，请重试")
    }

    suspend fun signOut() {
        accountLock.withLock { withContext(IO) { AiConfigStore.saveWorkBuddyAccount(null) } }
    }

    suspend fun <T> withAccount(
        retryUnauthorized: Boolean = true,
        request: suspend (AiWorkBuddyAccount) -> T,
    ): T {
        val current = accountLock.withLock {
            val local = requireAccount()
            if (local.expiresAt?.let { it <= System.currentTimeMillis() / 1000L + 60 } == true) {
                refresh(local)
            } else {
                local
            }
        }
        currentCoroutineContext().ensureActive()
        return try {
            request(current)
        } catch (error: AuthException) {
            if (!retryUnauthorized || error.status != 401) throw error
            val refreshed = accountLock.withLock {
                val latest = requireAccount()
                if (latest.accessToken != current.accessToken) latest else refresh(latest)
            }
            currentCoroutineContext().ensureActive()
            request(refreshed)
        }
    }

    /** 返回当前账号可用的文本模型 ID 列表（按上游 `agents[cli].models` 口径过滤）。 */
    suspend fun listModels(): List<String> = withAccount { account ->
        val reply = withContext(IO) {
            readJson(request(MODELS_PATH).workBuddyAuthorization(account).build())
        }.requireData()
        val agent = reply.arrayOrNull("agents")?.filterIsInstance<JsonObject>()
            ?.firstOrNull { it.text("name") == "cli" } ?: throw AuthException("模型响应缺少 cli 能力声明")
        val offered = agent.arrayOrNull("models")?.mapNotNull {
            it.takeIf { entry -> entry.isJsonPrimitive && entry.asJsonPrimitive.isString }?.asString
        }.orEmpty().distinct()
        val details = reply.arrayOrNull("models")?.filterIsInstance<JsonObject>()
            ?.associateBy { it.text("id").orEmpty() }.orEmpty()
        val blockedPrefixes = listOf("nes-", "completion-", "codewise-")
        val blockedTags = setOf("text-to-image", "image-to-image", "text-to-video", "image-to-video")
        offered.mapNotNull { id ->
            val item = details[id] ?: return@mapNotNull null
            val disabled = item.get("disabled")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
            val output = item.long("maxOutputTokens")?.takeIf { it in 1..Int.MAX_VALUE }
            val tags = item.arrayOrNull("tags")?.mapNotNull {
                it.takeIf { tag -> tag.isJsonPrimitive && tag.asJsonPrimitive.isString }?.asString
            }.orEmpty()
            if (disabled || blockedPrefixes.any { id.startsWith(it, ignoreCase = true) } ||
                (output != null && output <= 256) || tags.any { it in blockedTags }
            ) {
                null
            } else {
                id
            }
        }.ifEmpty { throw AuthException("未获取到可用文本模型") }
    }

    fun applyChatHeaders(builder: Request.Builder, account: AiWorkBuddyAccount): Request.Builder =
        builder.workBuddyAuthorization(account)
            .header("Accept", "text/event-stream, application/json")

    fun checkStreamEnvelope(json: JsonObject) {
        val code = json.code()
        if (code != null && code != 0) throw AuthException("WorkBuddy 返回错误码 #$code", providerCode = code)
        if (json.get("error")?.isJsonNull == false) throw AuthException("WorkBuddy 流式响应出错")
    }

    private fun requireAccount(): AiWorkBuddyAccount {
        val local = account() ?: throw AuthException("请先登录 WorkBuddy 账号")
        if (local.reauthorizationRequired) throw AuthException("WorkBuddy 登录已失效，请重新登录")
        return local
    }

    private suspend fun refresh(account: AiWorkBuddyAccount): AiWorkBuddyAccount =
        withContext(IO + NonCancellable) {
            val request = request("/v2/plugin/auth/token/refresh").apply {
                header("X-Refresh-Token", account.refreshToken)
                account.enterpriseId?.let { header("X-Enterprise-Id", it) }
                post("{}".toRequestBody(JSON_MEDIA_TYPE))
            }.build()
            val tokens = try {
                readJson(request).requireData()
            } catch (error: AuthException) {
                if (error.status != 401 && error.providerCode != INVALID_REFRESH_CODE) throw error
                AiConfigStore.saveWorkBuddyAccount(account.copy(reauthorizationRequired = true))
                throw AuthException("WorkBuddy 登录已失效，请重新登录")
            }
            account.copy(
                accessToken = tokens.token("accessToken"),
                refreshToken = tokens.safeHeader("refreshToken") ?: account.refreshToken,
                domain = tokens.domain() ?: account.domain,
                expiresAt = tokens.expiration(System.currentTimeMillis() / 1000L),
            ).also(AiConfigStore::saveWorkBuddyAccount)
        }

    private fun request(path: String): Request.Builder = Request.Builder()
        .url(API + path)
        .header("User-Agent", "Legado-Android")
        .header("Accept", "application/json")

    private fun stateRequest(path: String, state: String): Request.Builder =
        request(path).url((API + path).toHttpUrl().newBuilder().addQueryParameter("state", state).build())

    private fun Request.Builder.workBuddyAuthorization(account: AiWorkBuddyAccount): Request.Builder = apply {
        header("Authorization", "Bearer ${account.accessToken}")
        account.uid?.let { header("X-User-Id", it) }
        account.enterpriseId?.let { header("X-Enterprise-Id", it) }
        account.domain?.let { header("X-Domain", it) }
    }

    private fun readJson(request: Request): JsonObject {
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw AuthException("WorkBuddy 请求失败 HTTP ${response.code}", status = response.code)
            }
            return response.parseJson() ?: throw AuthException("WorkBuddy 响应格式无效")
        }
    }

    private fun Response.parseJson(): JsonObject? = runCatching {
        JsonParser.parseString(peekBody(MAX_RESPONSE_BYTES).string()).asJsonObject
    }.getOrNull()

    private fun JsonObject.requireData(): JsonObject {
        val code = code() ?: throw AuthException("WorkBuddy 响应缺少 code")
        if (code != 0) throw AuthException("WorkBuddy 返回错误码 #$code", providerCode = code)
        return get("data")?.takeIf { it.isJsonObject }?.asJsonObject
            ?: throw AuthException("WorkBuddy 响应缺少 data")
    }

    private fun JsonObject.code(): Int? = long("code")
        ?.takeIf { it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() }?.toInt()

    private fun JsonObject.text(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonObject.long(key: String): Long? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString?.toLongOrNull()

    private fun JsonObject.arrayOrNull(key: String) = get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun JsonObject.safeHeader(key: String): String? = text(key)?.takeIf { value ->
        value.all { it in '!'..'~' }
    }

    private fun JsonObject.token(key: String): String = safeHeader(key) ?: throw AuthException("响应缺少 $key")

    private fun JsonObject.expiration(now: Long): Long? =
        long("expiresIn")?.takeIf { it in 1..315_360_000 }?.let { now + it }

    private fun JsonObject.domain(): String? = safeHeader("domain")?.let { value ->
        val url = (if ("://" in value) value else "https://$value").toHttpUrlOrNull()
        url?.takeIf { it.isSafeWorkBuddyEndpoint() }?.host
    }

    private fun HttpUrl.isSafeWorkBuddyEndpoint(): Boolean =
        isHttps && port == 443 && username.isEmpty() && password.isEmpty() &&
            isWorkBuddyHost(host)

    private fun isWorkBuddyHost(host: String) =
        host == "copilot.tencent.com" || host == "codebuddy.cn" || host.endsWith(".codebuddy.cn") ||
            host == "workbuddy.cn" || host.endsWith(".workbuddy.cn")
}
