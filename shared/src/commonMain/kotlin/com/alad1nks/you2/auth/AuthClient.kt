package com.alad1nks.you2.auth

import com.alad1nks.you2.core.model.AuthError

internal data class AuthUser(val id: String, val email: String)

internal interface AuthClient {
    val currentUser: AuthUser?
    val restoringSession: Boolean get() = false

    fun observeUser(onChange: (AuthUser?) -> Unit): () -> Unit

    fun signIn(email: String, password: String, complete: (AuthError?) -> Unit)

    fun signInWithGoogle(idToken: String, complete: (AuthError?) -> Unit) = complete(AuthError.GOOGLE)

    fun register(email: String, password: String, complete: (AuthError?) -> Unit)

    fun resetPassword(email: String, complete: (AuthError?) -> Unit)

    fun signOut(): AuthError? = AuthError.UNKNOWN

    fun signOut(complete: (AuthError?) -> Unit) = complete(signOut())
}
