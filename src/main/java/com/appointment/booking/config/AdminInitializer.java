package com.appointment.booking.config;

import com.appointment.booking.entity.Role;
import com.appointment.booking.entity.User;
import com.appointment.booking.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * При первом запуске создаёт администратора, если в базе нет ни одного ADMIN.
 * Почему не в SQL-миграции: хеш пароля в репозитории = известный всем пароль.
 * Пароль берётся из ADMIN_PASSWORD; если переменная не задана, генерируется случайный
 * и один раз выводится в лог запуска.
 */
@Component
public class AdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminProperties properties;

    public AdminInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder, AdminProperties properties) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        String password = properties.password();
        boolean generated = password == null || password.isBlank();
        if (generated) {
            byte[] bytes = new byte[12];
            new SecureRandom().nextBytes(bytes);
            password = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        }
        User admin = new User();
        admin.setUsername(properties.username());
        admin.setEmail(properties.email());
        admin.setFullName("Administrator");
        admin.setPassword(passwordEncoder.encode(password));
        admin.setRole(Role.ADMIN);
        userRepository.save(admin);
        if (generated) {
            log.warn("Created administrator '{}' with a random password: {}  (set ADMIN_PASSWORD to choose your own)",
                    properties.username(), password);
        } else {
            log.info("Created administrator '{}' (password from ADMIN_PASSWORD)", properties.username());
        }
    }
}
