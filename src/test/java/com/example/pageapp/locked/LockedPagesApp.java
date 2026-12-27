package com.example.pageapp.locked;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/** A site that asks for a login everywhere. The CMS's own chain is asked first, but only claims {@code /cms/**}. */
@SpringBootApplication
public class LockedPagesApp {

    @Bean
    SecurityFilterChain siteSecurityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth.anyRequest().authenticated());
        http.httpBasic(Customizer.withDefaults());
        return http.build();
    }
}
