package namesandaddresses;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Tietoturvakonfiguraatio (Spring Security).
 *
 * Alkuperäisen esimerkin WebSecurityConfigurerAdapter on poistettu uusista
 * Spring Security -versioista. Nykyään konfiguraatio on SecurityFilterChain-bean.
 *
 * Spring Security tekee automaattisesti paljon sellaista, mikä muissa
 * esimerkeissä kirjoitetaan itse:
 *   - kirjautumislomake (/login) ja uloskirjautuminen (/logout)
 *   - istuntotunnisteen vaihto kirjautuessa (session fixation protection)
 *   - CSRF-suojaus (Cross-Site Request Forgery) lomakkeille
 */
@Configuration
@EnableWebSecurity
public class SecurityConfiguration {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                        .anyRequest().authenticated())  // kaikki sivut vaativat kirjautumisen
                .formLogin(form -> form.permitAll())    // lomakkeeseen pääsee kirjautumatta
                .logout(logout -> logout.permitAll());
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // Salasanoja ei tallenneta selväkielisinä, vaan bcrypt-tiivisteinä (hash).
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService(PasswordEncoder encoder) {
        // Muistissa oleva käyttäjä (in-memory user): hei / maailma
        return new InMemoryUserDetailsManager(
                User.withUsername("hei")
                        .password(encoder.encode("maailma"))
                        .roles("USER")
                        .build());
    }
}
