package com.jammes.geladeira

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AuthUiState {
    data object Loading : AuthUiState
    data class SignedIn(val snap: AuthSnapshot, val warning: String? = null) : AuthUiState
    data class Error(val message: String) : AuthUiState
}

class AuthViewModel(
    private val repo: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _state = MutableStateFlow<AuthUiState>(AuthUiState.Loading)
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            // garante sempre um user (anônimo no primeiro uso)
            runCatching { repo.ensureAnonymous() }
                .onFailure { _state.value = AuthUiState.Error(it.message ?: "Erro no login anônimo") }

            // observa mudanças (link, sign-in, sign-out, etc.)
            repo.authState().collect { snap ->
                if (snap == null) {
                    // se virou null por qualquer motivo (signOut), garante novo anônimo
                    runCatching { repo.ensureAnonymous() }
                        .onFailure { _state.value = AuthUiState.Error(it.message ?: "Erro no login anônimo") }
                } else {
                    _state.value = AuthUiState.SignedIn(snap)
                }
            }
        }
    }

    // -------------------------
    // CADASTRAR (link)
    // -------------------------

    fun signUpEmail(email: String, password: String) = viewModelScope.launch {
        _state.value = AuthUiState.Loading
        runCatching { repo.signUpEmailAndLink(email.trim(), password) }
            .onSuccess { _state.value = AuthUiState.SignedIn(it) }
            .onFailure { _state.value = AuthUiState.Error(prettyAuthError(it, isSignUp = true)) }
    }

    fun signUpGoogle(context: Context, webClientId: String) = viewModelScope.launch {
        _state.value = AuthUiState.Loading
        runCatching { repo.signUpGoogleAndLink(context, webClientId) }
            .onSuccess { _state.value = AuthUiState.SignedIn(it) }
            .onFailure { _state.value = AuthUiState.Error(prettyAuthError(it, isSignUp = true)) }
    }

    // -------------------------
    // ENTRAR (login + merge + deletar anon)
    // -------------------------

    fun signInEmail(email: String, password: String) = viewModelScope.launch {
        _state.value = AuthUiState.Loading
        runCatching { repo.signInEmailAndMergeThenDeleteAnon(email.trim(), password) }
            .onSuccess {
                // Se chegou aqui, já fez merge e tentou deletar anon (best-effort)
                _state.value = AuthUiState.SignedIn(it)
            }
            .onFailure {
                _state.value = AuthUiState.Error(prettyAuthError(it, isSignUp = false))
            }
    }

    fun signInGoogle(context: Context, webClientId: String) = viewModelScope.launch {
        _state.value = AuthUiState.Loading
        runCatching { repo.signInGoogleAndMergeThenDeleteAnon(context, webClientId) }
            .onSuccess { _state.value = AuthUiState.SignedIn(it) }
            .onFailure { _state.value = AuthUiState.Error(prettyAuthError(it, isSignUp = false)) }
    }

    fun signOut() = viewModelScope.launch {
        repo.signOut()
    }

    private fun prettyAuthError(t: Throwable, isSignUp: Boolean): String {
        return when (t) {
            is FirebaseAuthUserCollisionException ->
                if (isSignUp) {
                    "Já existe uma conta com essas credenciais. Use 'Entrar' em vez de 'Cadastrar'."
                } else {
                    "Conflito de conta. Tente novamente."
                }

            is FirebaseAuthWeakPasswordException ->
                "Senha fraca."

            is FirebaseAuthInvalidCredentialsException ->
                "Credenciais inválidas."

            else -> t.message ?: "Erro desconhecido."
        }
    }
}