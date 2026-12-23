package io.legado.app.ai

import android.app.Application
import androidx.lifecycle.viewModelScope
import io.legado.app.R
import io.legado.app.base.BaseViewModel
import io.legado.app.utils.stackTraceStr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 提供商管理页与编辑页共用的状态机。 */
class AiProviderViewModel(application: Application) : BaseViewModel(application) {

    private val _providers = MutableStateFlow<List<AiProviderConfig>>(emptyList())
    val providers = _providers.asStateFlow()

    private val _activeId = MutableStateFlow(AiProviderStore.WORKBUDDY_ID)
    val activeId = _activeId.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    private val _models = MutableStateFlow<List<String>>(emptyList())
    val models = _models.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading = _loading.asStateFlow()

    private val _account = MutableStateFlow(AiConfigStore.workBuddyAccount())
    val account = _account.asStateFlow()

    private val _keyConfigured = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val keyConfigured = _keyConfigured.asStateFlow()

    fun refresh() {
        val list = AiProviderStore.all()
        _providers.value = list
        _activeId.value = AiProviderStore.activeId()
        val account = AiConfigStore.workBuddyAccount()
        _account.value = account
        _keyConfigured.value = list.associate { config ->
            config.id to when (config.type) {
                AiProviderType.WORKBUDDY -> account?.reauthorizationRequired == false
                AiProviderType.OPENAI_COMPAT -> AiProviderStore.apiKey(config.id).isNotBlank()
            }
        }
    }

    fun clearMessage() = _message.update { null }

    fun setActive(id: String) {
        AiProviderStore.setActive(id)
        _activeId.value = id
        _message.value = context.getString(R.string.ai_config_saved)
    }

    fun setEnabled(id: String, enabled: Boolean) {
        AiProviderStore.setEnabled(id, enabled)
        refresh()
    }

    fun delete(id: String) {
        AiProviderStore.delete(id)
        refresh()
        _message.value = context.getString(R.string.ai_provider_deleted)
    }

    fun save(config: AiProviderConfig, apiKey: String) {
        AiProviderStore.save(config)
        if (config.type == AiProviderType.OPENAI_COMPAT) {
            AiProviderStore.saveApiKey(config.id, apiKey)
        }
        refresh()
        _message.value = context.getString(R.string.ai_config_saved)
    }

    fun resetBuiltIn(id: String) {
        val default = AiProviderStore.builtIn().firstOrNull { it.id == id } ?: return
        AiProviderStore.save(default)
        AiProviderStore.saveApiKey(id, "")
        refresh()
        _message.value = context.getString(R.string.ai_config_saved)
    }

    fun loadModels(config: AiProviderConfig, apiKey: String) {
        viewModelScope.launch {
            _loading.update { true }
            runCatching {
                AiChatClient.listModels(AiProviderStore.resolvedModelsUrl(config), apiKey)
            }.onSuccess { list ->
                _models.value = list
                _message.value = context.getString(R.string.ai_models_fetched, list.size)
            }.onFailure { error -> showError(error) }
                .also { _loading.update { false } }
        }
    }

    fun testConnection(config: AiProviderConfig, apiKey: String) {
        viewModelScope.launch {
            _loading.update { true }
            runCatching { AiChatClient.testConnection(config, apiKey) }
                .onSuccess { _message.value = context.getString(R.string.ai_provider_test_ok) }
                .onFailure { error -> showError(error) }
                .also { _loading.update { false } }
        }
    }

    fun signIn(openBrowser: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { WorkBuddyAuth.signIn(openBrowser) }
                .onSuccess { account ->
                    _account.value = account
                    _message.value = context.getString(
                        R.string.ai_signed_in_as,
                        account.nickname ?: account.id,
                    )
                }
                .onFailure { error -> showError(error) }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            WorkBuddyAuth.signOut()
            _account.value = null
            _message.value = context.getString(R.string.ai_sign_out_done)
        }
    }

    fun loadWorkBuddyModels(onLoaded: (String) -> Unit) {
        viewModelScope.launch {
            _loading.update { true }
            runCatching { WorkBuddyAuth.listModels() }
                .onSuccess { list ->
                    _models.value = list
                    val first = list.firstOrNull().orEmpty()
                    onLoaded(first)
                    _message.value = context.getString(R.string.ai_models_loaded, list.size, first)
                }
                .onFailure { error -> showError(error) }
                .also { _loading.update { false } }
        }
    }

    private fun showError(error: Throwable) {
        _message.value = error.message?.takeIf { it.isNotBlank() }
            ?: error.stackTraceStr.take(200)
    }
}
