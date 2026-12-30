package dev.valonso.vyoo.ui.people

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.model.PersonRole
import dev.valonso.vyoo.data.model.StaffMember
import dev.valonso.vyoo.data.repo.ContentSources
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.userMessage
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PersonRoleTab(@param:StringRes val label: Int) {
    ALL(R.string.filter_all),
    ACTING(R.string.acting),
    CREW(R.string.crew),
}

data class PersonUiState(
    val isLoading: Boolean = true,
    val isOffline: Boolean = false,
    val errorMessage: UiText? = null,
    val person: StaffMember? = null,
    val roles: List<PersonRole> = emptyList(),
    val selectedTab: PersonRoleTab = PersonRoleTab.ALL,
) {
    private val rolesByTab: Map<PersonRoleTab, List<PersonRole>> = run {
        val (acting, crew) = roles.partition { it.kind.equals("actor", ignoreCase = true) || it.character != null }
        mapOf(PersonRoleTab.ALL to roles, PersonRoleTab.ACTING to acting, PersonRoleTab.CREW to crew)
    }

    /** Tabs only help telling someone's acting from their crew work when there are both. */
    val hasBothTabs: Boolean get() = rolesByTab.values.all { it.isNotEmpty() }

    val visibleRoles: List<PersonRole> get() = rolesIn(selectedTab)

    fun rolesIn(tab: PersonRoleTab): List<PersonRole> = rolesByTab.getValue(tab)
}

@AssistedInject
class PersonViewModel(
    @Assisted private val slug: String,
    private val catalog: CatalogApi,
    private val sources: ContentSources,
) : ViewModel() {
    private val _state = MutableStateFlow(PersonUiState())
    val state: StateFlow<PersonUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val source = sources.get()
            _state.value = PersonUiState(isLoading = source.isAvailable, isOffline = source.isOffline)
            if (!source.isAvailable) return@launch
            runSuspendCatching {
                coroutineScope {
                    val roles = async { catalog.personRoles(slug) }
                    catalog.person(slug) to roles.await()
                }
            }.onSuccess { (person, roles) ->
                _state.update { it.copy(isLoading = false, person = person, roles = roles) }
            }.onFailure { e ->
                _state.update { it.copy(isLoading = false, errorMessage = e.userMessage(R.string.could_not_load_person)) }
            }
        }
    }

    fun selectTab(tab: PersonRoleTab) = _state.update { it.copy(selectedTab = tab) }

    @AssistedFactory
    fun interface Factory {
        fun create(slug: String): PersonViewModel
    }
}
