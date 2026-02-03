package org.cloud.anonymous.androidb2clogin.network

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST
import retrofit2.http.Url

/**
 * Servicio Retrofit para intercambio de tokens con Azure AD B2C.
 * Implementa el token endpoint de OAuth 2.0.
 * 
 * Returns Response<ResponseBody> to handle B2C error responses properly.
 * B2C may return HTTP 200 with an error JSON, which would fail kotlinx.serialization
 * if we tried to parse it as TokenResponse directly.
 */
interface TokenService {
    
    /**
     * Intercambia un código de autorización por tokens (access, refresh, id).
     * 
     * Returns Response<ResponseBody> to allow manual parsing of:
     * - Success: Parse as TokenResponse
     * - Error: Parse as TokenErrorResponse
     * 
     * @param url URL del token endpoint (dinámico por policy)
     * @param grantType Siempre "authorization_code"
     * @param code El código de autorización recibido del WebView
     * @param redirectUri El mismo redirect_uri usado en /authorize
     * @param clientId El client_id de la aplicación
     * @param codeVerifier El code_verifier PKCE (secreto, nunca enviado antes)
     */
    @FormUrlEncoded
    @POST
    suspend fun exchangeCode(
        @Url url: String,
        @Field("grant_type") grantType: String = "authorization_code",
        @Field("code") code: String,
        @Field("redirect_uri") redirectUri: String,
        @Field("client_id") clientId: String,
        @Field("code_verifier") codeVerifier: String
    ): Response<ResponseBody>
    
    /**
     * Refresca un access token expirado usando el refresh token.
     *
     * @param url URL del token endpoint
     * @param grantType Siempre "refresh_token"
     * @param refreshToken El refresh token almacenado
     * @param clientId El client_id de la aplicación
     * @param scope Los scopes solicitados (opcional, usa los originales si se omite)
     */
    @FormUrlEncoded
    @POST
    suspend fun refreshToken(
        @Url url: String,
        @Field("grant_type") grantType: String = "refresh_token",
        @Field("refresh_token") refreshToken: String,
        @Field("client_id") clientId: String,
        @Field("scope") scope: String? = null
    ): Response<ResponseBody>
}
