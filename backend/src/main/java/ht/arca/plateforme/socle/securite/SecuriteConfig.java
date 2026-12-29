package ht.arca.plateforme.socle.securite;

import ht.arca.plateforme.commun.securite.Chiffreur;
import ht.arca.plateforme.socle.service.ParametresSecurite;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;

/**
 * Sécurité de l'API (dossier de conception, section 8.3) :
 * session dans un cookie HttpOnly, protection CSRF adaptée à une application React,
 * permission exigée par chaque point d'API ({@code @PreAuthorize}).
 */
@Configuration
@EnableMethodSecurity
@EnableJpaAuditing(auditorAwareRef = "auteurCourant")
@EnableScheduling
@EnableConfigurationProperties(ParametresSecurite.class)
public class SecuriteConfig {

    /**
     * Règles d'accès HTTP : l'API exige une session, sauf la connexion, la documentation et l'état du serveur ; toute
     * autre adresse est refusée.
     */
    @Bean
    SecurityFilterChain filtreSecurite(HttpSecurity http, RafraichissementDroitsFiltre rafraichissement,
                                       ApercuLectureSeuleFiltre lectureSeule)
            throws Exception {
        http.authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/api/docs/**").permitAll()
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().denyAll())
                .csrf(csrf -> csrf.spa())
                .sessionManagement(s -> s
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(f -> f.changeSessionId()))
                .securityContext(c -> c.securityContextRepository(depotContexte()))
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .addFilterAfter(rafraichissement, SecurityContextHolderFilter.class)
                .addFilterAfter(lectureSeule, RafraichissementDroitsFiltre.class)
                .httpBasic(b -> b.disable())
                .formLogin(f -> f.disable())
                .logout(l -> l.disable());
        return http.build();
    }

    /** Le filtre ne s'exécute que dans la chaîne de sécurité, pas une seconde fois comme filtre servlet. */
    @Bean
    FilterRegistrationBean<RafraichissementDroitsFiltre> enregistrementRafraichissement(
            RafraichissementDroitsFiltre filtre) {
        FilterRegistrationBean<RafraichissementDroitsFiltre> enregistrement = new FilterRegistrationBean<>(filtre);
        enregistrement.setEnabled(false);
        return enregistrement;
    }

    @Bean
    FilterRegistrationBean<ApercuLectureSeuleFiltre> enregistrementLectureSeule(ApercuLectureSeuleFiltre filtre) {
        FilterRegistrationBean<ApercuLectureSeuleFiltre> enregistrement = new FilterRegistrationBean<>(filtre);
        enregistrement.setEnabled(false);
        return enregistrement;
    }

    @Bean
    SecurityContextRepository depotContexte() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    PasswordEncoder encodeurMotDePasse() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    Chiffreur chiffreur(ParametresSecurite parametres) {
        return new Chiffreur(parametres.cleChiffrement());
    }

    /**
     * L'horloge de toute l'application, réglée sur l'heure d'Haïti même quand le serveur est en UTC.
     * Sans cela, entre 19 h et minuit à Port-au-Prince, « aujourd'hui » serait déjà le lendemain.
     * Les instants enregistrés en base ne changent pas : seul le calcul du jour dépend du fuseau.
     */
    @Bean
    Clock horloge(@Value("${arca.fuseau-affichage}") String fuseau) {
        return Clock.system(ZoneId.of(fuseau));
    }

    /** Remplit cree_par / modifie_par avec l'utilisateur connecté. */
    @Bean
    AuditorAware<Long> auteurCourant() {
        return () -> Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                .map(a -> a.getPrincipal() instanceof UtilisateurConnecte u ? u.id() : null);
    }
}
