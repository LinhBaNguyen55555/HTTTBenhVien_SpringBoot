package com.benhvien.htttbenhvien.config;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.security.HospitalAuthenticationProvider;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    private static final String STAFF_LOGIN = "/Admin/Account/Login";
    private static final String PATIENT_LOGIN = "/Account/Login";

    @Bean
    @Order(1)
    SecurityFilterChain staffSignIn(HttpSecurity http, HospitalAuthenticationProvider provider) throws Exception {
        return portalSignIn(http, provider, STAFF_LOGIN, false);
    }

    @Bean
    @Order(2)
    SecurityFilterChain patientSignIn(HttpSecurity http, HospitalAuthenticationProvider provider) throws Exception {
        return portalSignIn(http, provider, PATIENT_LOGIN, true);
    }

    private SecurityFilterChain portalSignIn(HttpSecurity http, HospitalAuthenticationProvider provider,
            String route, boolean patient) throws Exception {
        return http.securityMatcher(PathPatternRequestMatcher.pathPattern(HttpMethod.POST, route))
                .authenticationProvider(provider)
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .formLogin(form -> form.loginPage(route).loginProcessingUrl(route)
                        .usernameParameter(patient ? "PhoneNumber" : "username")
                        .passwordParameter(patient ? "Password" : "password")
                        .authenticationDetailsSource(request -> patient ? "patient" : "staff")
                        .successHandler(this::signedIn)
                        .failureHandler((request,response,failure) -> {
                            String target = localTarget(request.getParameter("returnUrl"));
                            response.sendRedirect(request.getContextPath() + route + "?error" + (target == null ? "" :
                                    "&returnUrl=" + URLEncoder.encode(target, StandardCharsets.UTF_8)));
                        }))
                .build();
    }

    // Only these landing pages are safe to open in observation mode.
    // Some other GET handlers (e.g. Examine) can create medical records.
    private static OrRequestMatcher deskOverview(String controller) {
        String path = "/Admin/" + controller;
        return new OrRequestMatcher(
                PathPatternRequestMatcher.pathPattern(HttpMethod.GET, path),
                PathPatternRequestMatcher.pathPattern(HttpMethod.GET, path + "/"),
                PathPatternRequestMatcher.pathPattern(HttpMethod.GET, path + "/Index"));
    }

    private static String localTarget(String value) {
        if (value == null || !value.startsWith("/") || value.startsWith("//") || value.contains("\\")) return null;
        try {
            URI uri = URI.create(value);
            if (uri.getRawAuthority() != null || uri.getRawFragment() != null ||
                    !uri.getRawPath().matches("/[a-zA-Z0-9_./-]*")) return null;
            return value;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, HospitalAuthenticationProvider provider) throws Exception {
        return http.authenticationProvider(provider)
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers("/", "/login", "/test-db", "/error", "/css/access.css").permitAll();
                    auth.requestMatchers(org.springframework.http.HttpMethod.GET, "/Home", "/Home/**", "/assets/**",
                            "/favicon.ico", "/css/site.css", "/js/site.js", "/lib/**",
                            "/About", "/About/**", "/Guide", "/Guide/**", "/Service", "/Service/**",
                            "/Doctor", "/Doctor/**", "/Specialty", "/Specialty/**", "/News", "/News/**", "/news/*.jpg", "/news/*.jpeg", "/news/*.png", "/news/*.webp", "/tin-tuc/**",
                            "/Admin/Account/AccessDenied", "/Contact", "/Contact/Index", "/Account/Login", "/Account/Register", "/Admin/Account/Login").permitAll();
                    auth.requestMatchers("/workspace").authenticated();
                    auth.requestMatchers("/Admin/DoctorSchedule/Personal").hasRole("DOCTOR");
                    auth.requestMatchers(org.springframework.http.HttpMethod.GET,"/Admin/DoctorSchedule","/Admin/DoctorSchedule/","/Admin/DoctorSchedule/Index").hasAnyRole("ADMIN","RECEPTION");
                    auth.requestMatchers("/Admin/DoctorSchedule/**").hasRole("ADMIN");
                    auth.requestMatchers(org.springframework.http.HttpMethod.GET,"/Admin/CashierWorkspace/PaymentCallbackVnpay","/Admin/CashierWorkspace/PaymentNotificationVnpay")
                            .access(AuthorizationManagers.not(AuthorityAuthorizationManager.hasRole("ADMIN")));
                    auth.requestMatchers("/Admin/CashierWorkspace/PrintInvoice","/Admin/CashierWorkspace/PrintInvoice/*").hasAnyRole("DOCTOR","ACCOUNTING","CASHIER");
                    auth.requestMatchers(deskOverview("CashierWorkspace")).hasAnyRole("ADMIN","CASHIER","ACCOUNTING");
                    auth.requestMatchers("/Admin/CashierWorkspace","/Admin/CashierWorkspace/**").hasAnyRole("CASHIER","ACCOUNTING");
                    auth.requestMatchers(deskOverview("EmergencyWorkspace")).hasAnyRole("ADMIN","EMERGENCY");
                    auth.requestMatchers("/Admin/EmergencyWorkspace","/Admin/EmergencyWorkspace/**","/Admin/Patient/SearchByPhone").hasRole("EMERGENCY");
                    auth.requestMatchers(deskOverview("DoctorWorkspace")).hasAnyRole("ADMIN","DOCTOR");
                    auth.requestMatchers("/Admin/DoctorWorkspace","/Admin/DoctorWorkspace/**").hasRole("DOCTOR");
                    auth.requestMatchers("/Admin/PharmacyWorkspace/PrintPrescription","/Admin/PharmacyWorkspace/PrintPrescription/*").hasAnyRole("DOCTOR","PHARMACY","EMERGENCY");
                    auth.requestMatchers(deskOverview("PharmacyWorkspace")).hasAnyRole("ADMIN","PHARMACY");
                    auth.requestMatchers("/Admin/PharmacyWorkspace","/Admin/PharmacyWorkspace/**").hasRole("PHARMACY");
                    auth.requestMatchers("/Admin/Prescription","/Admin/Prescription/**").hasAnyRole("ADMIN","DOCTOR","PHARMACY");
                    auth.requestMatchers("/Admin/RecordService","/Admin/RecordService/**").hasAnyRole("ADMIN","DOCTOR","LAB");
                    auth.requestMatchers(deskOverview("LabWorkspace")).hasAnyRole("ADMIN","LAB");
                    auth.requestMatchers("/Admin/LabWorkspace","/Admin/LabWorkspace/**").hasRole("LAB");
                    auth.requestMatchers(deskOverview("ReceptionWorkspace")).hasAnyRole("ADMIN","RECEPTION");
                    auth.requestMatchers("/Admin/ReceptionWorkspace","/Admin/ReceptionWorkspace/**").hasRole("RECEPTION");
                    auth.requestMatchers("/Admin/Patient/ActivationCode/**").hasRole("RECEPTION");
                    auth.requestMatchers("/Admin/Patient","/Admin/Patient/**").hasAnyRole("ADMIN","DOCTOR","NURSE","RECEPTION","CASHIER","ACCOUNTING");
                    auth.requestMatchers("/Admin/IcdDictionary","/Admin/IcdDictionary/**").hasRole("ADMIN");
                    auth.requestMatchers("/Admin/MedicalRecord","/Admin/MedicalRecord/**").hasAnyRole("ADMIN","DOCTOR");
                    auth.requestMatchers("/Admin/Appointment","/Admin/Appointment/**").hasAnyRole("ADMIN","DOCTOR","NURSE","RECEPTION");
                    auth.requestMatchers(org.springframework.http.HttpMethod.GET,
                            "/Admin/Invoice","/Admin/Invoice/","/Admin/Invoice/Index",
                            "/Admin/Invoice/Details","/Admin/Invoice/Details/*")
                            .hasAnyRole("ADMIN","CASHIER","ACCOUNTING","RECEPTION");
                    auth.requestMatchers("/Admin/Invoice","/Admin/Invoice/**").hasAnyRole("ADMIN","CASHIER","ACCOUNTING");
                    auth.requestMatchers("/Admin/FinancialReport","/Admin/FinancialReport/**").hasAnyRole("ADMIN","CASHIER","ACCOUNTING");
                    auth.requestMatchers("/Admin/MedicalService","/Admin/MedicalService/**").hasAnyRole("ADMIN","LAB");
                    auth.requestMatchers("/Admin/Medicine","/Admin/Medicine/**","/Admin/MedicalSupply","/Admin/MedicalSupply/**").hasAnyRole("ADMIN","PHARMACY");
                    auth.requestMatchers("/Admin/Account/Profile").hasAnyRole("ADMIN","DOCTOR","NURSE","RECEPTION","LAB","PHARMACY","CASHIER","ACCOUNTING","EMERGENCY");
                    auth.requestMatchers("/Admin/Account","/Admin/Account/**").hasRole("ADMIN");
                    auth.requestMatchers("/Admin/Article","/Admin/Article/**","/Admin/WebMenu","/Admin/WebMenu/**","/Admin/Employee","/Admin/Employee/**","/Admin/Room","/Admin/Room/**","/Admin/Bed","/Admin/Bed/**").hasRole("ADMIN");
                    auth.requestMatchers("/Admin/Contact","/Admin/Contact/**","/Admin/Department","/Admin/Department/**").hasRole("ADMIN");
                    auth.requestMatchers("/Booking", "/Booking/**", "/Profile", "/Profile/**").hasRole("PATIENT");
                    auth.requestMatchers("/admin/vendor/fontawesome-free/**").permitAll();
                    auth.requestMatchers("/Admin", "/Admin/Home", "/Admin/Home/Index","/admin/css/**","/admin/img/**","/admin/js/**","/admin/vendor/**")
                            .hasAnyRole("ADMIN","DOCTOR","NURSE","RECEPTION","LAB","PHARMACY","CASHIER","ACCOUNTING","EMERGENCY");
                    auth.requestMatchers(org.springframework.http.HttpMethod.GET, "/lab-results/**")
                            .hasAnyRole("ADMIN","LAB","DOCTOR","EMERGENCY","PATIENT");
                    auth.requestMatchers(org.springframework.http.HttpMethod.POST, "/Contact/Index", "/Account/Register", "/AiChat/SendMessage").permitAll();
                    auth.requestMatchers("/danh-muc").hasAnyRole("ADMIN", "PHARMACY", "LAB");
                    for (var catalog : Catalog.values()) {
                        String[] roles = Arrays.stream(Workspace.values()).filter(catalog::visibleTo)
                                .map(Enum::name).toArray(String[]::new);
                        auth.requestMatchers(catalog.path(), catalog.path() + "/**").hasAnyRole(roles);
                    }
                    for (Workspace space : Workspace.values()) {
                        String[] roles = Arrays.stream(Workspace.values()).filter(space::allows)
                                .map(Enum::name).toArray(String[]::new);
                        auth.requestMatchers(space.getPath(), space.getPath() + "/**").hasAnyRole(roles);
                    }
                    auth.anyRequest().denyAll();
                })
                .exceptionHandling(errors -> errors.authenticationEntryPoint((request,response,failure) -> {
                    String path=request.getRequestURI().substring(request.getContextPath().length());
                    boolean patient=path.matches("/(Booking|Profile)(/.*)?");
                    response.sendRedirect(request.getContextPath()+(patient?"/Account/Login":"/Admin/Account/Login"));
                }))
                .formLogin(form -> form.loginPage("/login")
                        .authenticationDetailsSource(request -> request.getParameter("portal"))
                        .successHandler(this::signedIn)
                        .failureHandler((request, response, failure) -> {
                            String portal = "patient".equals(request.getParameter("portal")) ? "patient" : "staff";
                            response.sendRedirect(request.getContextPath() + "/login?error&portal=" + portal);
                        }))
                .logout(logout -> logout.logoutRequestMatcher(new OrRequestMatcher(
                        PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/logout"),
                        PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/Account/Logout"),
                        PathPatternRequestMatcher.pathPattern(HttpMethod.POST, "/Admin/Account/Logout")))
                        .logoutSuccessHandler((request,response,authentication) -> {
                            String path = request.getServletPath();
                            if (path.isEmpty()) path = request.getRequestURI().substring(request.getContextPath().length());
                            String next = switch (path) {
                                case "/Admin/Account/Logout" -> STAFF_LOGIN;
                                case "/Account/Logout" -> "/Home/Index";
                                default -> "/login?logout";
                            };
                            response.sendRedirect(request.getContextPath() + next);
                        }).deleteCookies("JSESSIONID"))
                .build();
    }

    private void signedIn(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException {
        var user = (HospitalPrincipal) authentication.getPrincipal();
        boolean patient = user.role() == Workspace.PATIENT;
        String loginPath = request.getRequestURI().substring(request.getContextPath().length());
        boolean staffForm = STAFF_LOGIN.equals(loginPath) || "admin".equals(request.getParameter("entry"));
        boolean patientForm = PATIENT_LOGIN.equals(loginPath) || "patient".equals(request.getParameter("portal"));
        var timeout = patient ? Duration.ofDays(7) : Duration.ofHours(8);
        var session = request.getSession();
        session.setMaxInactiveInterval(Math.toIntExact(timeout.toSeconds()));
        String remember = request.getParameter(PATIENT_LOGIN.equals(loginPath) ? "RememberMe" : "remember");
        if (patient && ("on".equals(remember) || "true".equalsIgnoreCase(remember))) {
            Cookie cookie = new Cookie("JSESSIONID", session.getId());
            cookie.setPath(request.getContextPath().isEmpty() ? "/" : request.getContextPath());
            cookie.setHttpOnly(true);
            cookie.setSecure(request.isSecure());
            cookie.setAttribute("SameSite", "Lax");
            cookie.setMaxAge(session.getMaxInactiveInterval());
            response.addCookie(cookie);
        }
        var cache = new org.springframework.security.web.savedrequest.HttpSessionRequestCache();
        var saved = cache.getRequest(request, response);
        cache.removeRequest(request, response);
        String target = localTarget(request.getParameter("returnUrl"));
        if (target == null && saved != null && "GET".equals(saved.getMethod())) {
            URI uri = URI.create(saved.getRedirectUrl());
            String path = uri.getRawPath();
            String context = request.getContextPath();
            if (path.startsWith(context + "/")) {
                path = path.substring(context.length());
                target = localTarget(path + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery()));
            }
        }
        String destination = user.role().getPath();
        if (patient && patientForm) destination = target == null ? "/Home/Index" : target;
        else if (staffForm) {
            boolean acceptsReturn=switch(user.role()) {
                case ADMIN,NURSE,EMERGENCY -> true;
                default -> false;
            };
            // AccountController sends staff without a dedicated login redirect to the common dashboard.
            destination = acceptsReturn ? (target != null ? target : "/Admin/Home/Index") : user.role().landingPage();
        }
        response.sendRedirect(request.getContextPath() + destination);
    }
}
