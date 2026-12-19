package com.alad1nks.you2.core.model

enum class AuthMode { SIGN_IN, REGISTER, RESET }

enum class AuthError {
    EMAIL,
    PASSWORD,
    PASSWORD_MISMATCH,
    CREDENTIALS,
    WEAK_PASSWORD,
    EMAIL_IN_USE,
    NETWORK,
    TOO_MANY_REQUESTS,
    UNKNOWN,
    GOOGLE,
}
