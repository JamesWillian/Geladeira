package com.jammes.geladeira.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jammes.geladeira.AuthSnapshot
import com.jammes.geladeira.AuthUiState
import com.jammes.geladeira.AuthViewModel
import com.jammes.geladeira.R

@Composable
fun AccountScreen(vm: AuthViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val ctx = LocalContext.current

    when (val s = state) {
        AuthUiState.Loading -> Box(
            Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) { CircularProgressIndicator() }

        is AuthUiState.Error -> Column(Modifier.padding(16.dp)) {
            Text("Erro: ${s.message}")
            Spacer(Modifier.height(12.dp))
            Button(onClick = { /* opcional */ }) { Text("Ok") }
        }

        is AuthUiState.SignedIn -> AccountContent(
            snap = s.snap,
            warning = s.warning,
            onSignUpEmail = vm::signUpEmail,
            onSignUpGoogle = { webClientId -> vm.signUpGoogle(ctx, webClientId) },
            onSignInEmail = vm::signInEmail,
            onSignInGoogle = { webClientId -> vm.signInGoogle(ctx, webClientId) },
            onSignOut = vm::signOut
        )
    }
}

@Composable
private fun AccountContent(
    snap: AuthSnapshot,
    warning: String?,
    onSignUpEmail: (String, String) -> Unit,
    onSignUpGoogle: (String) -> Unit,
    onSignInEmail: (String, String) -> Unit,
    onSignInGoogle: (String) -> Unit,
    onSignOut: () -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }

    val webClientId = stringResource(R.string.default_web_client_id)

    val scrollState = rememberScrollState()

    Column(modifier = Modifier
        .fillMaxSize()
        .verticalScroll(scrollState)
        .imePadding()
        .navigationBarsPadding()
        .padding(16.dp)
    ) {
        Text("UID: ${snap.uid}")
        Text("Anônimo: ${snap.isAnonymous}")
        Text("Email: ${snap.email ?: "-"}")
        Text("Providers: ${snap.providers.joinToString()}")

        if (!warning.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text("Aviso: $warning", color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onSignOut) { Text("Sair") }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider()

        // -----------------------
        // CADASTRAR (LINK)
        // -----------------------
        Spacer(Modifier.height(16.dp))
        Text("Cadastrar (criar conta nova)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Isso vincula no usuário atual (se anônimo) e mantém os dados/UID.",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = pass,
            onValueChange = { pass = it },
            label = { Text("Senha") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { onSignUpEmail(email.trim(), pass) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Cadastrar com Email/Senha (Link)")
        }

        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { onSignUpGoogle(webClientId) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Cadastrar com Google (Link)")
        }

        Spacer(Modifier.height(20.dp))
        HorizontalDivider()

        // -----------------------
        // ENTRAR (LOGIN + MERGE)
        // -----------------------
        Spacer(Modifier.height(16.dp))
        Text("Entrar (conta existente)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Ao entrar, o app faz merge dos dados do anônimo para sua conta e tenta deletar o usuário anônimo.",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { onSignInEmail(email.trim(), pass) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Entrar com Email/Senha (Login + Merge)")
        }

        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { onSignInGoogle(webClientId) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Entrar com Google (Login + Merge)")
        }
    }
}