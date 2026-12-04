
package com.digitalstore.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http
    ) throws Exception {

        http
                // ==========================================
                // CSRF
                // ==========================================

                // PayAnyWay отправляет уведомления извне,
                // поэтому для его webhook CSRF не требуется.
                // Остальные POST-запросы остаются защищёнными.

                .csrf(csrf -> csrf
                        .ignoringRequestMatchers(
                                "/api/payanyway/pay",
                                "/api/payanyway/check",
                                "/api/payanyway/notify"
                        )
                )

                // ==========================================
                // ПРАВИЛА ДОСТУПА
                // ==========================================

                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/",
                                "/product/**",
                                "/checkout/**",
                                "/css/**",
                                "/js/**",
                                "/images/**",
                                "/error",
                                "/uploads/products/**",
                                "/faq",
                                "/about",
                                "/help",
                                "/help/**",
                                "/articles",
                                "/articles/**",
                                "/legal/**",
                                "/privacy",
                                "/terms",
                                "/sitemap.xml",
                                "/robots.txt",
                                "/llms.txt",
                                "/llms-full.txt",
                                "/order-check",
                                "/order-check/**",
                                "/api/payanyway/pay",
                                "/api/payanyway/check",
                                "/api/payanyway/notify"
                        ).permitAll()

                        .requestMatchers("/admin/**")
                        .hasRole("ADMIN")

                        .anyRequest().denyAll()
                )

                // ==========================================
                // ВХОД АДМИНИСТРАТОРА
                // ==========================================

                .formLogin(login -> login
                        .defaultSuccessUrl(
                                "/admin/products",
                                true
                        )
                        .permitAll()
                )

                // ==========================================
                // ВЫХОД
                // ==========================================

                .logout(logout -> logout
                        .logoutSuccessUrl("/")
                );

        return http.build();
    }

    // ==========================================
    // АДМИНИСТРАТОР ДЛЯ DEV-ПРОФИЛЯ
    // ==========================================

    @Bean
    @Profile({"dev", "test"})
    public UserDetailsService userDetailsService(
            PasswordEncoder encoder
    ) {

        String username =
                System.getenv("DEV_ADMIN_USERNAME");

        String password =
                System.getenv("DEV_ADMIN_PASSWORD");

        if (username == null || username.isBlank()
                || password == null || password.isBlank()) {

            throw new IllegalStateException(
                    "Укажи DEV_ADMIN_USERNAME и DEV_ADMIN_PASSWORD"
            );
        }

        return new InMemoryUserDetailsManager(
                User.withUsername(username)
                        .password(encoder.encode(password))
                        .roles("ADMIN")
                        .build()
        );
    }

    // ==========================================
    // КОДИРОВАНИЕ ПАРОЛЕЙ
    // ==========================================

    @Bean
    public PasswordEncoder passwordEncoder() {

        return PasswordEncoderFactories
                .createDelegatingPasswordEncoder();
    }
}
