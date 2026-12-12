package com.facilityops.config;

import com.facilityops.auth.Role;
import com.facilityops.auth.User;
import com.facilityops.auth.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@Profile("!test")
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seedUser("admin", "admin@facilityops.local", "Platform Administrator", Role.ADMIN);
        seedUser("manager", "manager@facilityops.local", "Facility Operations Manager", Role.FACILITY_MANAGER);
        seedUser("viewer", "viewer@facilityops.local", "Operations Viewer", Role.VIEWER);
    }

    private void seedUser(String username, String email, String fullName, Role role) {
        if (!userRepository.existsByUsername(username)) {
            userRepository.save(new User(
                    UUID.randomUUID(),
                    username,
                    email,
                    passwordEncoder.encode("Password@123"),
                    fullName,
                    role
            ));
        }
    }
}
