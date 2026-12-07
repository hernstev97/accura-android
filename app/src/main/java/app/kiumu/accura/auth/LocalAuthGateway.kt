package app.kiumu.accura.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Lokaler Modus ohne Clerk-Login-Schranke: startet direkt in die lokale Datenbank.
 */
class LocalAuthGateway : AuthGateway {
    override val session: StateFlow<Session> = MutableStateFlow(Session.SignedIn)
    override val canSignOut: Boolean = false

    override suspend fun requestCode(email: String): AuthResult = AuthResult.Success
    override suspend fun verifyCode(code: String): AuthResult = AuthResult.Success
    override suspend fun signOut() = Unit
}
