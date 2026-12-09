package com.hutka.backend.auth.service;

import com.hutka.backend.auth.User;
import com.hutka.backend.auth.UserRepository;
import com.hutka.backend.auth.enums.VerificationStatus;
import com.hutka.backend.auth.dto.*;
import com.hutka.backend.auth.jwt.JwtService;
import com.hutka.backend.config.RequestFieldException;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDate;
import java.time.Period;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final int MIN_AGE = 18;

    private static final int LOGIN_MAX_ATTEMPTS = 10;
    private static final Duration LOGIN_WINDOW = Duration.ofMinutes(15);
    private static final int RESEND_MAX_ATTEMPTS = 3;
    private static final Duration RESEND_WINDOW = Duration.ofMinutes(10);
    private static final int FORGOT_MAX_ATTEMPTS = 3;
    private static final Duration FORGOT_WINDOW = Duration.ofHours(1);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final VerificationCodeService verificationCodeService;
    private final PasswordResetService passwordResetService;
    private final SessionInvalidationService sessionInvalidationService;
    private final RateLimitService rateLimitService;
    private final EmailService emailService;
    private final JwtService jwtService;

    @Value("${app.frontend-base-url}")
    private String frontendBaseUrl;

    
    private String dummyPasswordHash;

    @PostConstruct
    void initDummyHash() {
        dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    
    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    




    public void register(RegisterRequest request) {
        String email = normalize(request.email());

        int age = Period.between(request.birthDate(), LocalDate.now()).getYears();
        if (age < MIN_AGE) {
            throw new RequestFieldException("birthDate",
                    "Регистрация доступна только с " + MIN_AGE + " лет");
        }
        // Неподтверждённый аккаунт не блокирует email: старая запись заменяется новой (created_at обновится).
        userRepository.findByEmail(email).ifPresent(existing -> {
            if (existing.isEmailVerified()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Email уже зарегистрирован");
            }
            userRepository.deleteIfUnverified(existing.getId());
            verificationCodeService.invalidate(email);
        });

        User user = User.builder()
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .email(email)
                .phone(request.phone().trim())
                .birthDate(request.birthDate())
                .passwordHash(passwordEncoder.encode(request.password()))
                .emailVerified(false)
                .verificationStatus(VerificationStatus.unverified)
                .partner(false)
                .build();

        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email уже зарегистрирован");
        }

        // Письмо не ушло — не оставляем «мусорный» аккаунт, иначе email залипнет как занятый.
        try {
            sendVerificationCode(email);
        } catch (RuntimeException e) {
            userRepository.deleteIfUnverified(user.getId());
            verificationCodeService.invalidate(email);
            throw e;
        }
    }

    @Transactional
    public AuthResponse verifyEmail(VerifyEmailRequest request) {
        String email = normalize(request.email());

        if (!verificationCodeService.verify(email, request.code())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Неверный или истёкший код");
        }
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Неверный или истёкший код"));
        requireNotBlocked(user);
        user.setEmailVerified(true);
        userRepository.save(user);

        return AuthResponse.bearer(jwtService.generateToken(user.getId(), user.getEmail()));
    }

    



    public void resendCode(String email) {
        String normalized = normalize(email);
        rateLimitService.check("resend-code:" + normalized, RESEND_MAX_ATTEMPTS, RESEND_WINDOW);

        userRepository.findByEmail(normalized)
                .filter(user -> !user.isEmailVerified())
                .ifPresent(user -> sendVerificationCode(normalized));
    }

    public AuthResponse login(LoginRequest request) {
        String email = normalize(request.email());
        String limitKey = "login:" + email;
        rateLimitService.check(limitKey, LOGIN_MAX_ATTEMPTS, LOGIN_WINDOW);

        User user = userRepository.findByEmail(email).orElse(null);

        String hashToCheck = user != null ? user.getPasswordHash() : dummyPasswordHash;
        boolean passwordOk = passwordEncoder.matches(request.password(), hashToCheck);

        if (user == null || !passwordOk) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Неверный email или пароль");
        }
        requireNotBlocked(user);
        if (!user.isEmailVerified()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Подтвердите email перед входом");
        }
        rateLimitService.reset(limitKey);
        return AuthResponse.bearer(jwtService.generateToken(user.getId(), user.getEmail()));
    }

    @Transactional
    public void submitLicense(UUID userId, LicenseRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден"));

        
        if (user.getVerificationStatus() == VerificationStatus.verified) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Водительское удостоверение уже подтверждено");
        }
        if (request.licenseIssueDate().isBefore(user.getBirthDate())) {
            throw new RequestFieldException("licenseIssueDate",
                    "Дата выдачи не может быть раньше даты рождения");
        }

        user.setLicenseNumber(request.licenseNumber().trim());
        user.setLicenseIssueDate(request.licenseIssueDate());
        user.setVerificationStatus(VerificationStatus.pending);
        userRepository.save(user);
    }

    



    public void forgotPassword(ForgotPasswordRequest request) {
        String email = normalize(request.email());
        rateLimitService.check("forgot-password:" + email, FORGOT_MAX_ATTEMPTS, FORGOT_WINDOW);

        userRepository.findByEmail(email).ifPresent(user -> {
            try {
                String token = passwordResetService.generateToken(user.getEmail());
                String resetLink = frontendBaseUrl + "/reset-password?token=" + token;
                emailService.sendPasswordResetLink(user.getEmail(), resetLink);
            } catch (RuntimeException e) {
                log.error("Не удалось отправить письмо восстановления пароля", e);
            }
        });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String email = passwordResetService.consumeToken(request.token());
        if (email == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ссылка недействительна или истёк срок действия");
        }
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Пользователь не найден"));
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        sessionInvalidationService.invalidateAllSessions(user.getId());
    }

    /** 16.2: заблокированный пользователь не получает новый JWT; старые токены гасит AdminUserDirectoryService.block. */
    private static void requireNotBlocked(User user) {
        if (user.isBlocked()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Аккаунт заблокирован. Причина: " + user.getBlockedReason());
        }
    }

    private void sendVerificationCode(String email) {
        String code = verificationCodeService.generateAndStore(email);
        emailService.sendVerificationCode(email, code);
    }
}
