package pushkar.chorus.music.ui.screens.auth

sealed interface AuthUiState {
    data object Idle : AuthUiState
    data class Loading(val progress: Int = 0) : AuthUiState
    data object Validating : AuthUiState
    data class Success(val accountLabel: String? = null) : AuthUiState
    data class Error(val message: String, val canRetry: Boolean = true) : AuthUiState
}
