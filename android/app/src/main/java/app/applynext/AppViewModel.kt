package app.applynext

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import org.json.JSONObject

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val store = Store(app)

    var jobs by mutableStateOf<List<Job>>(emptyList()); private set
    var marks by mutableStateOf(store.marks()); private set
    var kept by mutableStateOf(store.kept()); private set
    var profile by mutableStateOf(store.profile()); private set
    var loading by mutableStateOf(true); private set
    var refreshing by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null)
    var lastRefresh by mutableStateOf(store.lastRefresh); private set

    init {
        viewModelScope.launch {
            jobs = Repo.cached(app)
            if (jobs.isNotEmpty()) loading = false
            rejudge()
            loading = false
            Repo.tidy()
        }
    }

    private suspend fun rejudge() {
        runCatching { Repo.judge(getApplication()) }
            .onSuccess { jobs = it }
            .onFailure { message = "Could not read the saved jobs: ${it.message}" }
    }

    fun reload() {
        viewModelScope.launch { rejudge() }
    }

    /** The app came to the front: show what the background check found, and look again if that was a while ago. */
    fun opened() {
        if (!store.described || refreshing) return
        if (System.currentTimeMillis() - store.lastRefresh > 30 * 60 * 1000L) refresh(force = false)
        else if (!loading) reload()
    }

    fun refresh(force: Boolean = true) {
        if (refreshing) return
        refreshing = true
        viewModelScope.launch {
            runCatching { Repo.download(getApplication(), force) { part -> viewModelScope.launch { jobs = part; loading = false } } }
                .onSuccess {
                    rejudge()
                    lastRefresh = store.lastRefresh
                    store.seen = store.seen + jobs.map { it.id }
                }
                .onFailure { message = "No internet or the site is down. Showing saved jobs." }
            refreshing = false
            Repo.tidy()
        }
    }

    fun setMark(job: Job, mark: Mark?) {
        store.setMark(job, mark)
        marks = store.marks()
        kept = store.kept()
    }

    /** Move a job to "yes" or "no" by hand, or back to the app's answer with null. */
    fun move(job: Job, to: String?) {
        store.setMove(job.id, to)
        jobs = jobs.map { if (it.id == job.id) it.moved(to) else it }
        kept = store.kept()
    }

    fun updateProfile(change: (JSONObject) -> Unit) {
        val next = JSONObject(profile.toString()).also(change)
        store.saveProfile(next)
        profile = next
        viewModelScope.launch { rejudge() }
    }

    /** A job from the latest list, or the saved copy of a marked one. */
    fun job(id: String): Job? = jobs.find { it.id == id } ?: kept.find { it.id == id }
}
