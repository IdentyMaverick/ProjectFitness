package viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.grozzbear.projectfitness.data.local.repository.WorkoutRepository
import data.local.entity.WorkoutHistoryEntity
import data.local.entity.WorkoutHistoryFull
import data.remote.FirebaseWriteAccess
import data.remote.StorageRepository
import data.remote.UserProfile
import data.remote.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val userRepository: UserRepository,
    private val repo: WorkoutRepository,
    private val storageRepository: StorageRepository,
) : ViewModel() {
    private val _profileState = MutableStateFlow<ProfileUiState>(ProfileUiState.Loading)
    val profileState: StateFlow<ProfileUiState> = _profileState
    private val _workoutHistoryFull = MutableStateFlow<List<WorkoutHistoryFull>>(emptyList())
    private val userId = MutableStateFlow("")
    val workoutHistoryFull =
        userId
            .flatMapLatest { uid ->
                repo.sessions.observeWorkoutHistoryOther(uid)
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList(),
            )
    private val targetNickname = MutableStateFlow("")
    val userHistory: StateFlow<List<WorkoutHistoryEntity>> =
        targetNickname
            .flatMapLatest { nickname ->
                if (nickname.isBlank()) {
                    flowOf(emptyList())
                } else {
                    repo.sessions.observeUserWorkoutHistory(nickname)
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList(),
            )

    fun setUserId(uid: String) {
        userId.value = uid
    }

    fun load(uid: String) {
        viewModelScope.launch {
            _profileState.value = ProfileUiState.Loading
            try {
                val profile = userRepository.getUserProfile(uid) ?: UserProfile()
                _profileState.value = ProfileUiState.Ready(profile)
            } catch (e: Exception) {
                _profileState.value = ProfileUiState.Error(e.message ?: "Profile laod failed")
            }
        }
    }

    fun changePhoto(uid: String, uri: Uri) {
        viewModelScope.launch {
            try {
                val signedInUid =
                    FirebaseWriteAccess.signedInUid(FirebaseAuth.getInstance().currentUser?.uid)
                        ?: return@launch
                if (!FirebaseWriteAccess.canUploadProfilePhoto(signedInUid, uid)) return@launch
                val url = storageRepository.uploadProfilePhoto(signedInUid, uri)
                userRepository.updatePhotoUrl(signedInUid, url)

                val updated = userRepository.getUserProfile(signedInUid) ?: UserProfile()
                _profileState.value = ProfileUiState.Ready(updated)
            } catch (e: Exception) {
                _profileState.value = ProfileUiState.Error(e.message ?: "Photo upload failed")
            }
        }
    }

    fun loadUserWorkouts(targetNickname: String) {
        this.targetNickname.value = targetNickname
    }
}
