/*
 * Copyright (c) 2026 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.about

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import java.io.File

class UpdateViewModel : ViewModel() {
    sealed class State {
        object Idle : State()
        object Checking : State()
        class Available(val release: AppRelease) : State()
        class UpToDate(val version: String) : State()
        class Downloading(val release: AppRelease, val received: Long, val total: Long) : State()
        class Downloaded(val release: AppRelease, val file: File) : State()
        class Failed(val message: String) : State()
    }

    private val _state = MutableLiveData<State>(State.Idle)
    val state: LiveData<State> = _state

    private var job: Job? = null

    fun checkForUpdate() {
        if (job?.isActive == true) {
            return
        }
        _state.value = State.Checking
        job = viewModelScope.launch {
            _state.value = try {
                val release = fetchLatestRelease()
                if (isUpdateAvailable(release.tagName)) {
                    State.Available(release)
                } else {
                    State.UpToDate(currentVersionTag)
                }
            } catch (e: NoSuchElementException) {
                State.Failed(application.getString(R.string.update_no_apk))
            } catch (e: Exception) {
                State.Failed(e.message ?: e.toString())
            }
        }
    }

    fun downloadUpdate(release: AppRelease) {
        if (job?.isActive == true) {
            return
        }
        val file = updateApkFile(release)
        _state.value = State.Downloading(release, 0, release.apkSize)
        job = viewModelScope.launch {
            _state.value = try {
                downloadUpdateApk(release, file) { received, total ->
                    _state.postValue(State.Downloading(release, received, total))
                }
                State.Downloaded(release, file)
            } catch (e: CancellationException) {
                file.delete()
                throw e
            } catch (e: Exception) {
                file.delete()
                State.Failed(e.message ?: e.toString())
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _state.value = State.Idle
    }

    fun reset() {
        if (job?.isActive != true) {
            _state.value = State.Idle
        }
    }
}