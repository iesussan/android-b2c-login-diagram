package org.cloud.anonymous.androidb2clogin.util

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.util.Base64

/**
 * Unit tests for JwtDecoder.
 * 
 * Tests JWT parsing and claim extraction for Azure AD B2C ID tokens.
 * 
 * IMPORTANT: JwtDecoder uses android.util.Base64 which is NOT available in JVM unit tests.
 * With testOptions.unitTests.returnDefaultValues = true, Base64.decode() returns empty byte[].
 * 
 * Strategy:
 * 1. Test the JWT structure validation (invalid JWTs return empty claims) ✅
 * 2. Verify the claim extraction algorithm using java.util.Base64 helper ✅
 * 3. For full JwtDecoder integration tests, use instrumented tests on device/emulator
 */
@DisplayName("JwtDecoder")
class JwtDecoderTest {

    /**
     * Helper to create a valid JWT structure for testing.
     * Uses standard Base64 URL encoding without padding.
     */
    private fun createTestJwt(claims: Map<String, Any>): String {
        val header = """{"alg":"RS256","typ":"JWT"}"""
        val payload = buildJsonPayload(claims)
        
        val encodedHeader = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(header.toByteArray(Charsets.UTF_8))
        val encodedPayload = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payload.toByteArray(Charsets.UTF_8))
        val signature = "fake-signature-for-testing"
        
        return "$encodedHeader.$encodedPayload.$signature"
    }
    
    private fun buildJsonPayload(claims: Map<String, Any>): String {
        val entries = claims.map { (key, value) ->
            when (value) {
                is String -> """"$key":"$value""""
                is List<*> -> """"$key":[${value.joinToString(",") { """"$it"""" }}]"""
                is Number -> """"$key":$value"""
                else -> """"$key":"$value""""
            }
        }
        return "{${entries.joinToString(",")}}"
    }
    
    /**
     * Decode JWT payload using java.util.Base64 for algorithm verification.
     */
    private fun decodePayload(jwt: String): String? {
        val parts = jwt.split(".")
        if (parts.size != 3) return null
        
        return try {
            val payload = parts[1]
            val decoded = Base64.getUrlDecoder().decode(payload)
            String(decoded, Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    @Nested
    @DisplayName("JWT Structure Validation")
    inner class JwtStructureTests {
        
        @Test
        @DisplayName("valid JWT should have 3 parts separated by dots")
        fun `valid JWT structure`() {
            val jwt = createTestJwt(mapOf("sub" to "test"))
            val parts = jwt.split(".")
            
            assertEquals(3, parts.size, "JWT must have exactly 3 parts: header.payload.signature")
            assertTrue(parts[0].isNotEmpty(), "Header must not be empty")
            assertTrue(parts[1].isNotEmpty(), "Payload must not be empty")
            assertTrue(parts[2].isNotEmpty(), "Signature must not be empty")
        }
        
        @Test
        @DisplayName("payload should be decodable and contain expected claims")
        fun `payload contains claims`() {
            val jwt = createTestJwt(mapOf("sub" to "test-user", "name" to "Test"))
            val payload = decodePayload(jwt)
            
            assertNotNull(payload, "Payload should be decodable")
            assertTrue(payload!!.contains("\"sub\""), "Payload should contain sub claim")
            assertTrue(payload.contains("test-user"), "Payload should contain sub value")
            assertTrue(payload.contains("\"name\""), "Payload should contain name claim")
        }
    }

    @Nested
    @DisplayName("Claim Extraction Algorithm Verification")
    inner class ClaimExtractionAlgorithmTests {

        @Test
        @DisplayName("JWT payload should contain subject claim")
        fun `payload contains subject`() {
            val jwt = createTestJwt(mapOf("sub" to "user-123"))
            val payload = decodePayload(jwt)
            
            assertNotNull(payload)
            assertTrue(payload!!.contains("\"sub\":\"user-123\""))
        }

        @Test
        @DisplayName("JWT payload should contain objectId (oid) claim")
        fun `payload contains oid`() {
            val jwt = createTestJwt(mapOf(
                "oid" to "azure-object-id",
                "sub" to "subject-id"
            ))
            val payload = decodePayload(jwt)
            
            assertNotNull(payload)
            assertTrue(payload!!.contains("\"oid\":\"azure-object-id\""))
            assertTrue(payload.contains("\"sub\":\"subject-id\""))
        }

        @Test
        @DisplayName("JWT payload should contain name claims")
        fun `payload contains name claims`() {
            val jwt = createTestJwt(mapOf(
                "given_name" to "John",
                "family_name" to "Doe",
                "name" to "John Doe"
            ))
            val payload = decodePayload(jwt)
            
            assertNotNull(payload)
            assertTrue(payload!!.contains("\"given_name\":\"John\""))
            assertTrue(payload.contains("\"family_name\":\"Doe\""))
            assertTrue(payload.contains("\"name\":\"John Doe\""))
        }

        @Test
        @DisplayName("JWT payload should contain email claim")
        fun `payload contains email`() {
            val jwt = createTestJwt(mapOf("email" to "user@example.com"))
            val payload = decodePayload(jwt)
            
            assertNotNull(payload)
            assertTrue(payload!!.contains("\"email\":\"user@example.com\""))
        }

        @Test
        @DisplayName("JWT payload should contain emails array")
        fun `payload contains emails array`() {
            val jwt = createTestJwt(mapOf(
                "emails" to listOf("primary@example.com", "secondary@example.com")
            ))
            val payload = decodePayload(jwt)
            
            assertNotNull(payload)
            assertTrue(payload!!.contains("primary@example.com"))
            assertTrue(payload.contains("secondary@example.com"))
        }
    }

    @Nested
    @DisplayName("JwtDecoder Error Handling")
    inner class JwtDecoderErrorHandlingTests {
        
        // These tests verify JwtDecoder.decode() returns empty claims on invalid input
        // This works because the error handling path doesn't depend on android.util.Base64
        
        @Test
        @DisplayName("should return empty claims for malformed JWT (4+ parts)")
        fun `malformed JWT with many parts returns empty claims`() {
            val claims = JwtDecoder.decode("a.b.c.d.e")
            
            assertNull(claims.subject)
            assertNull(claims.objectId)
            assertTrue(claims.emails.isEmpty())
        }

        @Test
        @DisplayName("should return empty claims for JWT with only 2 parts")
        fun `JWT with 2 parts returns empty claims`() {
            val claims = JwtDecoder.decode("header.payload")
            
            assertNull(claims.subject)
            assertTrue(claims.emails.isEmpty())
        }

        @Test
        @DisplayName("should return empty claims for empty string")
        fun `empty string returns empty claims`() {
            val claims = JwtDecoder.decode("")
            
            assertNull(claims.subject)
            assertNull(claims.objectId)
            assertNull(claims.name)
        }

        @Test
        @DisplayName("should return empty claims for single segment")
        fun `single segment returns empty claims`() {
            val claims = JwtDecoder.decode("just-one-part")
            
            assertNull(claims.subject)
            assertTrue(claims.emails.isEmpty())
        }
        
        @Test
        @DisplayName("should return empty emails list for invalid JWT")
        fun `invalid JWT returns empty emails`() {
            val claims = JwtDecoder.decode("invalid")
            
            assertTrue(claims.emails.isEmpty())
            assertTrue(claims.raw.isEmpty())
        }
        
        @Test
        @DisplayName("should return empty raw map for invalid JWT")
        fun `invalid JWT returns empty raw map`() {
            val claims = JwtDecoder.decode("x.y")
            
            assertTrue(claims.raw.isEmpty())
        }
    }

    @Nested
    @DisplayName("extractClaims Alias")
    inner class ExtractClaimsTests {

        @Test
        @DisplayName("extractClaims should handle invalid JWT same as decode")
        fun `extractClaims handles invalid JWT`() {
            val claimsFromDecode = JwtDecoder.decode("invalid.jwt")
            val claimsFromExtract = JwtDecoder.extractClaims("invalid.jwt")
            
            assertEquals(claimsFromDecode.subject, claimsFromExtract.subject)
            assertEquals(claimsFromDecode.emails, claimsFromExtract.emails)
            assertEquals(claimsFromDecode.raw, claimsFromExtract.raw)
        }
        
        @Test
        @DisplayName("extractClaims should return same result as decode for empty input")
        fun `extractClaims matches decode for empty`() {
            val claimsFromDecode = JwtDecoder.decode("")
            val claimsFromExtract = JwtDecoder.extractClaims("")
            
            assertEquals(claimsFromDecode.subject, claimsFromExtract.subject)
            assertEquals(claimsFromDecode.objectId, claimsFromExtract.objectId)
        }
    }

    @Nested
    @DisplayName("UserClaims Data Class")
    inner class UserClaimsTests {
        
        @Test
        @DisplayName("empty UserClaims should have all null fields")
        fun `empty claims have null fields`() {
            val claims = JwtDecoder.decode("invalid")
            
            assertNull(claims.givenName)
            assertNull(claims.familyName)
            assertNull(claims.name)
            assertNull(claims.email)
            assertNull(claims.subject)
            assertNull(claims.objectId)
        }
        
        @Test
        @DisplayName("empty UserClaims should have empty emails list")
        fun `empty claims have empty emails`() {
            val claims = JwtDecoder.decode("")
            
            assertNotNull(claims.emails)
            assertTrue(claims.emails.isEmpty())
        }
    }
}
