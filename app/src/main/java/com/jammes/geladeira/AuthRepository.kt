package com.jammes.geladeira

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class AuthSnapshot(
    val uid: String,
    val isAnonymous: Boolean,
    val email: String?,
    val providers: List<String>,
)

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val merger: UserDataMerger = NoOpUserDataMerger,
) {

    fun authState(): Flow<AuthSnapshot?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { fa ->
            val u = fa.currentUser
            trySend(u?.toSnapshot())
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun ensureAnonymous(): AuthSnapshot {
        val current = auth.currentUser
        if (current != null) return current.toSnapshot()

        val result = auth.signInAnonymously().await()
        return result.user!!.toSnapshot()
    }

    // -------------------------
    // CADASTRO (criar conta nova) -> LINK
    // -------------------------

    /**
     * Cadastro com Email/Senha:
     * - Se estiver anônimo, "promove" a conta fazendo link.
     * - Se NÃO estiver anônimo, isso vira um "erro de UX" (usuário já está em conta real).
     */
    suspend fun signUpEmailAndLink(email: String, password: String): AuthSnapshot {
        val user = auth.currentUser ?: error("Sem usuário logado")

        val credential = EmailAuthProvider.getCredential(email, password)
        val res = user.linkWithCredential(credential).await()
        return res.user!!.toSnapshot()
    }

    /**
     * Cadastro com Google:
     * - Se estiver anônimo, faz link do Google no mesmo UID.
     */
    suspend fun signUpGoogleAndLink(context: Context, webClientId: String): AuthSnapshot {
        val user = auth.currentUser ?: error("Sem usuário logado")
        val googleIdToken = getGoogleIdToken(context, webClientId)
        val firebaseCredential = GoogleAuthProvider.getCredential(googleIdToken, null)

        val res = user.linkWithCredential(firebaseCredential).await()
        return res.user!!.toSnapshot()
    }

    // -------------------------
    // LOGIN (conta existente) -> SIGN-IN + MERGE + DELETE ANON
    // -------------------------

    /**
     * Login com Email/Senha:
     * - Faz signIn na conta existente
     * - Se havia um anônimo antes, faz merge anonUid -> uidReal
     * - Tenta deletar o usuário anônimo (best-effort)
     */
    suspend fun signInEmailAndMergeThenDeleteAnon(email: String, password: String): AuthSnapshot {
        val anonUser = auth.currentUser?.takeIf { it.isAnonymous }
        val anonUid = anonUser?.uid

        val res = auth.signInWithEmailAndPassword(email, password).await()
        val realUser = res.user ?: error("Login falhou: sem usuário")

        if (anonUid != null && anonUid != realUser.uid) {
            // 1) merge dados anon -> real
            merger.mergeAnonIntoUser(anonUid, realUser.uid)

            // 2) deleta o anônimo (best-effort)
            runCatching { anonUser.delete().await() }
        }

        return realUser.toSnapshot()
    }

    /**
     * Login com Google:
     * - Pega Google ID Token
     * - Faz signInWithCredential
     * - Se havia anônimo antes, merge + delete anon (best-effort)
     */
    suspend fun signInGoogleAndMergeThenDeleteAnon(context: Context, webClientId: String): AuthSnapshot {
        val anonUser = auth.currentUser?.takeIf { it.isAnonymous }
        val anonUid = anonUser?.uid

        val googleIdToken = getGoogleIdToken(context, webClientId)
        val firebaseCredential = GoogleAuthProvider.getCredential(googleIdToken, null)

        val res = auth.signInWithCredential(firebaseCredential).await()
        val realUser = res.user ?: error("Login Google falhou: sem usuário")

        if (anonUid != null && anonUid != realUser.uid) {
            merger.mergeAnonIntoUser(anonUid, realUser.uid)
            runCatching { anonUser.delete().await() }
        }

        return realUser.toSnapshot()
    }

    suspend fun signOut() {
        auth.signOut()
    }

    // -------------------------
    // Helpers
    // -------------------------

    private suspend fun getGoogleIdToken(context: Context, webClientId: String): String {
        val cm = CredentialManager.create(context)

        // 1) tenta só contas já autorizadas
        val idOptionAuthorized = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(true)
            .build()

        val reqAuthorized = GetCredentialRequest.Builder()
            .addCredentialOption(idOptionAuthorized)
            .build()

        val credential = try {
            cm.getCredential(context, reqAuthorized).credential
        } catch (e: GetCredentialException) {
            // 2) fallback: permite qualquer conta
            val idOptionAny = GetGoogleIdOption.Builder()
                .setServerClientId(webClientId)
                .setFilterByAuthorizedAccounts(false)
                .build()

            val reqAny = GetCredentialRequest.Builder()
                .addCredentialOption(idOptionAny)
                .build()

            cm.getCredential(context, reqAny).credential
        }

        return try {
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        } catch (e: GoogleIdTokenParsingException) {
            throw IllegalStateException("Falha ao ler Google ID Token", e)
        }
    }
}

private fun FirebaseUser.toSnapshot(): AuthSnapshot =
    AuthSnapshot(
        uid = uid,
        isAnonymous = isAnonymous,
        email = email,
        providers = providerData.mapNotNull { it.providerId }.distinct()
    )