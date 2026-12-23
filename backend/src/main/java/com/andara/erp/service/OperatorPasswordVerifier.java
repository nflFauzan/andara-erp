package com.andara.erp.service;

import com.andara.erp.common.exception.AppException;
import com.andara.erp.common.exception.ErrorCode;
import com.andara.erp.entity.Role;
import com.andara.erp.entity.User;
import com.andara.erp.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class OperatorPasswordVerifier {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public OperatorPasswordVerifier(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public void verifyCurrentOperatorPassword(String username, String rawPassword) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_FOUND, "Pengguna tidak ditemukan"));

        if (!user.isActive() || user.getRole() != Role.OPERATOR) {
            throw new AppException(ErrorCode.FORBIDDEN, "Hanya akun Operator aktif yang dapat menghapus transaksi");
        }

        if (rawPassword == null || rawPassword.isBlank() || !passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new AppException(ErrorCode.INVALID_CONFIRMATION_PASSWORD, "Kata sandi Operator tidak sesuai");
        }
    }
}
