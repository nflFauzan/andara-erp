package com.andara.erp.service;

import com.andara.erp.common.exception.AppException;
import com.andara.erp.common.exception.ErrorCode;
import com.andara.erp.entity.Role;
import com.andara.erp.entity.User;
import com.andara.erp.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/andara_erp",
        "spring.datasource.username=andara_user",
        "spring.datasource.password=andara_dev_password_123"
})
class TransactionDeleteServiceTest {

    @Autowired
    private OperatorPasswordVerifier operatorPasswordVerifier;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void testOperatorPasswordVerifier() {
        // 1. Seeded active OPERATOR with valid password passes without throwing
        assertDoesNotThrow(() ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("operator", "operator123"));

        // 2. Wrong password throws INVALID_CONFIRMATION_PASSWORD (HTTP 400)
        AppException wrongPasswordEx = assertThrows(AppException.class, () ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("operator", "wrong-password"));
        assertEquals(ErrorCode.INVALID_CONFIRMATION_PASSWORD, wrongPasswordEx.getErrorCode());
        assertEquals(HttpStatus.BAD_REQUEST, wrongPasswordEx.getErrorCode().getHttpStatus());
        assertEquals("Kata sandi Operator tidak sesuai", wrongPasswordEx.getMessage());

        // 3. Blank or null password throws INVALID_CONFIRMATION_PASSWORD (HTTP 400)
        AppException blankPasswordEx = assertThrows(AppException.class, () ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("operator", "   "));
        assertEquals(ErrorCode.INVALID_CONFIRMATION_PASSWORD, blankPasswordEx.getErrorCode());

        AppException nullPasswordEx = assertThrows(AppException.class, () ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("operator", null));
        assertEquals(ErrorCode.INVALID_CONFIRMATION_PASSWORD, nullPasswordEx.getErrorCode());

        // 4. ADMIN user throws FORBIDDEN (HTTP 403)
        AppException adminEx = assertThrows(AppException.class, () ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("admin", "admin123"));
        assertEquals(ErrorCode.FORBIDDEN, adminEx.getErrorCode());
        assertEquals(HttpStatus.FORBIDDEN, adminEx.getErrorCode().getHttpStatus());

        // 5. Missing user throws USER_NOT_FOUND (HTTP 404)
        AppException missingUserEx = assertThrows(AppException.class, () ->
                operatorPasswordVerifier.verifyCurrentOperatorPassword("non_existent_operator_xyz", "operator123"));
        assertEquals(ErrorCode.USER_NOT_FOUND, missingUserEx.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, missingUserEx.getErrorCode().getHttpStatus());

        // 6. Inactive OPERATOR throws FORBIDDEN (HTTP 403)
        User inactiveOp = new User(
                "inactive_op_test_" + System.currentTimeMillis(),
                passwordEncoder.encode("secret123"),
                "Inactive Operator Test",
                Role.OPERATOR,
                false
        );
        inactiveOp = userRepository.save(inactiveOp);
        try {
            String inactiveUsername = inactiveOp.getUsername();
            AppException inactiveEx = assertThrows(AppException.class, () ->
                    operatorPasswordVerifier.verifyCurrentOperatorPassword(inactiveUsername, "secret123"));
            assertEquals(ErrorCode.FORBIDDEN, inactiveEx.getErrorCode());
            assertEquals(HttpStatus.FORBIDDEN, inactiveEx.getErrorCode().getHttpStatus());
        } finally {
            userRepository.delete(inactiveOp);
        }
    }
}
