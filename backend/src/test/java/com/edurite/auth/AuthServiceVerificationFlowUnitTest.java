package com.edurite.auth;

import com.edurite.auth.config.AuthOtpProperties;
import com.edurite.auth.dto.AuthResponse;
import com.edurite.auth.dto.ForgotPasswordOtpRequest;
import com.edurite.auth.dto.DevPasswordResetRequest;
import com.edurite.auth.dto.GoogleIdentity;
import com.edurite.auth.dto.GoogleLoginRequest;
import com.edurite.auth.dto.RegistrationResponse;
import com.edurite.auth.dto.ResetPasswordWithOtpRequest;
import com.edurite.auth.dto.StudentRegisterRequest;
import com.edurite.auth.dto.VerificationStatusResponse;
import com.edurite.auth.exception.InvalidOtpException;
import com.edurite.auth.service.AuthService;
import com.edurite.auth.service.GoogleTokenVerifierService;
import com.edurite.auth.service.OtpService;
import com.edurite.admin.entity.PlatformSetting;
import com.edurite.admin.service.PlatformSettingsService;
import com.edurite.compliance.service.ConsentService;
import com.edurite.common.exception.DuplicateEmailException;
import com.edurite.common.exception.InvalidCredentialsException;
import com.edurite.company.entity.CompanyApprovalStatus;
import com.edurite.company.entity.CompanyProfile;
import com.edurite.company.repository.CompanyProfileRepository;
import com.edurite.district.repository.DistrictAdminProfileRepository;
import com.edurite.district.repository.DistrictRepository;
import com.edurite.district.service.LocationService;
import com.edurite.gamification.service.GamificationService;
import com.edurite.notification.service.NotificationService;
import com.edurite.school.portal.repository.SchoolRegistrationRequestRepository;
import com.edurite.school.portal.repository.SchoolRepository;
import com.edurite.security.service.JwtService;
import com.edurite.student.entity.StudentProfile;
import com.edurite.student.repository.StudentProfileRepository;
import com.edurite.student.service.StudentProfileCompletionService;
import com.edurite.subscription.service.StudentPlanAccessService;
import com.edurite.subscription.service.SubscriptionService;
import com.edurite.user.entity.Role;
import com.edurite.user.entity.User;
import com.edurite.user.entity.UserStatus;
import com.edurite.user.repository.RoleRepository;
import com.edurite.user.repository.UserRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceVerificationFlowUnitTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private StudentProfileRepository studentProfileRepository;
    @Mock
    private CompanyProfileRepository companyProfileRepository;
    @Mock
    private DistrictRepository districtRepository;
    @Mock
    private DistrictAdminProfileRepository districtAdminProfileRepository;
    @Mock
    private LocationService locationService;
    @Mock
    private SchoolRepository schoolRepository;
    @Mock
    private SchoolRegistrationRequestRepository schoolRegistrationRequestRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private OtpService otpService;
    @Mock
    private ConsentService consentService;
    @Mock
    private GamificationService gamificationService;
    @Mock
    private StudentProfileCompletionService studentProfileCompletionService;
    @Mock
    private GoogleTokenVerifierService googleTokenVerifierService;
    @Mock
    private PlatformSettingsService platformSettingsService;
    @Mock
    private SubscriptionService subscriptionService;
    @Mock
    private StudentPlanAccessService studentPlanAccessService;
    @Mock
    private NotificationService notificationService;
    @Mock
    private TransactionTemplate transactionTemplate;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(studentPlanAccessService.getCurrentPlan(org.mockito.ArgumentMatchers.any())).thenAnswer(invocation ->
            studentPlanAccessService.hasPremiumAccess(invocation.getArgument(0)) ? com.edurite.subscription.entity.PlanType.PREMIUM : com.edurite.subscription.entity.PlanType.BASIC);

        authService = new AuthService(
                userRepository,
                roleRepository,
                studentProfileRepository,
                companyProfileRepository,
                districtRepository,
                districtAdminProfileRepository,
                locationService,
                schoolRepository,
                schoolRegistrationRequestRepository,
                passwordEncoder,
                jwtService,
                otpService,
                new AuthOtpProperties(true),
                consentService,
                gamificationService,
                studentProfileCompletionService,
                googleTokenVerifierService,
                platformSettingsService,
                subscriptionService,
                studentPlanAccessService,
                notificationService,
                transactionTemplate
        );

        PlatformSetting settings = new PlatformSetting();
        settings.setStudentRegistrationEnabled(true);
        settings.setCompanySelfRegistrationEnabled(true);
        settings.setMaintenanceModeEnabled(false);
        settings.setManualCompanyApprovalRequired(true);
        lenient().when(platformSettingsService.getCurrentSettingsEntity()).thenReturn(settings);
        lenient().when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(new SimpleTransactionStatus());
        });
        lenient().when(subscriptionService.initializeStudentTrialIfAbsent(any())).thenReturn(null);
        lenient().when(studentPlanAccessService.hasPremiumAccess(any())).thenReturn(false);
    }

    @Test
    void registrationRequiresEmailVerificationWithoutIssuingSession() {
        var emails = org.mockito.Mockito.mock(com.edurite.auth.service.EmailVerificationService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(authService, "emailVerificationService", emails);
        when(emails.send(any(User.class))).thenReturn(true);
        String email = "student@example.com";
        String phone = "+26770000000";
        Role studentRole = new Role();
        studentRole.setName("ROLE_STUDENT");

        when(userRepository.existsByEmailIgnoreCase(email)).thenReturn(false);
        when(userRepository.existsByPhoneNumber(phone)).thenReturn(false);
        when(roleRepository.findByName("ROLE_STUDENT")).thenReturn(Optional.of(studentRole));
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            if (user.getId() == null) {
                user.setId(UUID.randomUUID());
            }
            return user;
        });
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RegistrationResponse response = authService.registerStudent(studentRequest(email, phone));

        assertThat(response.verificationRequired()).isTrue();
        assertThat(response.message()).contains("Check your email");
        assertThat(response.accessToken()).isNull();

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository, atLeastOnce()).save(userCaptor.capture());
        User createdUser = userCaptor.getValue();
        assertThat(createdUser.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(createdUser.isEmailVerified()).isFalse();
        assertThat(createdUser.getPhoneNumber()).isEqualTo(phone);
        verify(otpService, never()).sendVerificationOtp(phone);
        assertThat(createdUser.isEmailVerificationRequired()).isTrue();
        verify(emails).send(createdUser);
        verify(subscriptionService, times(1)).initializeStudentTrialIfAbsent(any(UUID.class));
    }

    @Test
    void companyRegistrationSendsEmailAndPreservesPendingApprovalAndRole() {
        var emails = org.mockito.Mockito.mock(com.edurite.auth.service.EmailVerificationService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(authService, "emailVerificationService", emails);
        when(emails.send(any(User.class))).thenReturn(true);
        Role role = new Role(); role.setName("ROLE_COMPANY");
        when(roleRepository.findByName("ROLE_COMPANY")).thenReturn(Optional.of(role));
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(i -> {
            User value = i.getArgument(0); if (value.getId() == null) value.setId(UUID.randomUUID()); return value;
        });
        var response = authService.registerCompany(new com.edurite.auth.dto.CompanyRegisterRequest(
            "Example Company", "REG-001", null, "company@example.com", null, "+26770000088", "Contact", null, null, null, true, null, "Company@123"));
        var sent = ArgumentCaptor.forClass(User.class); verify(emails).send(sent.capture());
        assertThat(sent.getValue().getRoles()).extracting(Role::getName).containsExactly("ROLE_COMPANY");
        assertThat(sent.getValue().isEmailVerificationRequired()).isTrue();
        assertThat(response.verificationRequired()).isTrue(); assertThat(response.accessToken()).isNull();
        var profile = ArgumentCaptor.forClass(CompanyProfile.class); verify(companyProfileRepository).save(profile.capture());
        assertThat(profile.getValue().getStatus()).isEqualTo(CompanyApprovalStatus.PENDING);
        verify(otpService, never()).sendVerificationOtp(anyString());
    }

    @Test
    void registeredVerifiedStudentCanLoginWithSameEmailAndPasswordWithoutPasswordReset() {
        String email = "NewStudent@Example.COM";
        String normalizedEmail = "newstudent@example.com";
        String phone = "+26770000002";
        Role studentRole = new Role();
        studentRole.setName("ROLE_STUDENT");

        when(userRepository.existsByEmailIgnoreCase(normalizedEmail)).thenReturn(false);
        when(userRepository.existsByPhoneNumber(phone)).thenReturn(false);
        when(roleRepository.findByName("ROLE_STUDENT")).thenReturn(Optional.of(studentRole));
        when(passwordEncoder.encode("StrongPass@123")).thenReturn("encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            if (user.getId() == null) {
                user.setId(UUID.randomUUID());
            }
            return user;
        });
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));

        authService.registerStudent(studentRequest(email, phone));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository, atLeastOnce()).save(userCaptor.capture());
        User createdUser = userCaptor.getValue();
        createdUser.setEmailVerified(true);
        createdUser.setEmailVerificationRequired(false);

        when(userRepository.findByEmailIgnoreCase(normalizedEmail)).thenReturn(Optional.of(createdUser));
        when(userRepository.findById(createdUser.getId())).thenReturn(Optional.of(createdUser));
        when(passwordEncoder.matches("StrongPass@123", "encoded-password")).thenReturn(true);
        when(companyProfileRepository.findByUserId(createdUser.getId())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserId(createdUser.getId())).thenReturn(Optional.empty());
        when(jwtService.generateAccessToken(eq(createdUser), any(), eq(null), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(createdUser)).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.login(new com.edurite.auth.dto.LoginRequest(email, "StrongPass@123"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(createdUser.getEmail()).isEqualTo(normalizedEmail);
        verify(passwordEncoder).encode("StrongPass@123");
        verify(passwordEncoder).matches("StrongPass@123", "encoded-password");
        verify(otpService, never()).sendPasswordResetOtp(anyString());
    }

    @Test
    void duplicateEmailRegistrationFails() {
        when(userRepository.existsByEmailIgnoreCase("duplicate@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.registerStudent(studentRequest("duplicate@example.com", "+26770000001")))
                .isInstanceOf(DuplicateEmailException.class)
                .hasMessageContaining("duplicate@example.com");
    }

    @Test
    void unverifiedPasswordLoginCannotIssueSession() {
        User user = activeStudent("unverified@example.com", "+26770000010");
        user.setEmailVerified(false);
        user.setEmailVerificationRequired(true);
        when(userRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPass@123", "encoded-password")).thenReturn(true);
        assertThatThrownBy(() -> authService.login(new com.edurite.auth.dto.LoginRequest(user.getEmail(), "StrongPass@123")))
                .isInstanceOf(com.edurite.common.exception.EmailVerificationRequiredException.class);
        org.mockito.Mockito.verifyNoInteractions(jwtService);
    }

    @Test
    void loginWithValidCredentialsReturnsJwtWithoutOtpOrPasswordReset() {
        String email = "student@login.com";
        String phone = "+26770000010";
        User user = activeStudent(email, phone);

        when(userRepository.findByEmailIgnoreCase(email)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPass@123", "encoded-password")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(companyProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(jwtService.generateAccessToken(eq(user), any(), eq(null), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.login(new com.edurite.auth.dto.LoginRequest(email, "StrongPass@123"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isEqualTo("refresh-token");
        verify(otpService, never()).sendVerificationOtp(anyString());
        verify(otpService, never()).sendPasswordResetOtp(anyString());
        verify(passwordEncoder).matches("StrongPass@123", "encoded-password");
        verify(passwordEncoder, never()).encode("StrongPass@123");
        verify(gamificationService, times(1)).awardLoginPoints(user);
    }

    @Test
    void failedOptionalRewardsCannotRollbackSuccessfulLogin() {
        String email = "student@login.com";
        String phone = "+26770000010";
        User user = activeStudent(email, phone);

        when(userRepository.findByEmailIgnoreCase(email)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPass@123", "encoded-password")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(companyProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(jwtService.generateAccessToken(eq(user), any(), eq(null), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        var inLoginTransaction = new java.util.concurrent.atomic.AtomicBoolean(false);
        org.mockito.Mockito.doAnswer(invocation -> {
            inLoginTransaction.set(true);
            try {
                org.springframework.transaction.support.TransactionCallback<?> callback = invocation.getArgument(0);
                return callback.doInTransaction(new org.springframework.transaction.support.SimpleTransactionStatus());
            } finally { inLoginTransaction.set(false); }
        }).when(transactionTemplate).execute(any());
        org.mockito.Mockito.doAnswer(invocation -> {
            assertThat(inLoginTransaction.get()).as("Rewards must execute after the login transaction commits").isFalse();
            throw new org.springframework.dao.DataAccessResourceFailureException("Reward store unavailable");
        }).when(gamificationService).awardLoginPoints(user);

        AuthResponse response = authService.login(new com.edurite.auth.dto.LoginRequest(email, "StrongPass@123"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isEqualTo("refresh-token");
        verify(otpService, never()).sendVerificationOtp(anyString());
        verify(otpService, never()).sendPasswordResetOtp(anyString());
        verify(passwordEncoder).matches("StrongPass@123", "encoded-password");
        verify(passwordEncoder, never()).encode("StrongPass@123");
        verify(gamificationService, times(1)).awardLoginPoints(user);
    }

    @Test
    void ownerOverrideLoginAlwaysReturnsPremiumPlanType() {
        String email = "arnoldmadaz@gmail.com";
        String phone = "+26770000999";
        User user = activeStudent(email, phone);

        when(userRepository.findByEmailIgnoreCase(email)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPass@123", "encoded-password")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(companyProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(studentPlanAccessService.hasPremiumAccess(user.getId())).thenReturn(true);
        when(jwtService.generateAccessToken(eq(user), any(), eq(null), eq("PREMIUM"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.login(new com.edurite.auth.dto.LoginRequest(email, "StrongPass@123"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.user().planType()).isEqualTo("PREMIUM");
        assertThat(user.getPlanType()).isEqualTo(com.edurite.subscription.entity.PlanType.PREMIUM);
        verify(jwtService).generateAccessToken(eq(user), any(), eq(null), eq("PREMIUM"));
        verify(userRepository, atLeastOnce()).save(user);
    }

    @Test
    void loginIsCaseInsensitiveForRegisteredEmail() {
        User user = activeStudent("Student@Login.com", "+26770000011");

        when(userRepository.findByEmailIgnoreCase("student@login.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPass@123", "encoded-password")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(companyProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(jwtService.generateAccessToken(eq(user), any(), eq(null), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.login(new com.edurite.auth.dto.LoginRequest("STUDENT@LOGIN.COM", "StrongPass@123"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        verify(userRepository).findByEmailIgnoreCase("student@login.com");
        verify(passwordEncoder).matches("StrongPass@123", "encoded-password");
    }

    @Test
    void seededAdminUserCanLoginWithStoredPasswordHash() {
        User user = activeUser("admin@edurite.com", "+26770000012", "ROLE_ADMIN");

        when(userRepository.findByEmailIgnoreCase("admin@edurite.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Admin@123", "encoded-password")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(companyProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(jwtService.generateAccessToken(eq(user), any(), eq(null), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.login(new com.edurite.auth.dto.LoginRequest("admin@edurite.com", "Admin@123"));

        assertThat(response.primaryRole()).isEqualTo("ROLE_ADMIN");
        assertThat(response.accessToken()).isEqualTo("access-token");
    }

    @Test
    void companyUserCanLoginWithValidPassword() {
        User user = activeUser("company@edurite.com", "+26770000052", "ROLE_COMPANY");
        CompanyProfile profile = new CompanyProfile();
        profile.setUserId(user.getId());
        profile.setStatus(CompanyApprovalStatus.APPROVED);

        when(userRepository.findByEmailIgnoreCase("company@edurite.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Company@123", "encoded-password")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(companyProfileRepository.findByUserId(user.getId())).thenReturn(Optional.of(profile));
        when(jwtService.generateAccessToken(eq(user), any(), eq("APPROVED"), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.login(new com.edurite.auth.dto.LoginRequest("company@edurite.com", "Company@123"));

        assertThat(response.primaryRole()).isEqualTo("ROLE_COMPANY");
        assertThat(response.approvalStatus()).isEqualTo("APPROVED");
        assertThat(response.accessToken()).isEqualTo("access-token");
    }

    @Test
    void companyLoginWithWrongPasswordFails() {
        User user = activeUser("company@edurite.com", "+26770000053", "ROLE_COMPANY");

        when(userRepository.findByEmailIgnoreCase("company@edurite.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", "encoded-password")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new com.edurite.auth.dto.LoginRequest("company@edurite.com", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid password.");
    }

    @Test
    void deletedCompanyUserCannotLogin() {
        User user = activeUser("company@edurite.com", "+26770000054", "ROLE_COMPANY");
        user.setStatus(UserStatus.DELETED);
        user.setDeletedAt(java.time.OffsetDateTime.now());

        when(userRepository.findByEmailIgnoreCase("company@edurite.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Company@123", "encoded-password")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(new com.edurite.auth.dto.LoginRequest("company@edurite.com", "Company@123")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Account is inactive or suspended.");
    }

    @Test
    void schoolAdminTeacherAndSchoolStudentCanLogin() {
        User schoolAdmin = activeUser("schooladmin@edurite.com", "+26770000100", "ROLE_SCHOOL_ADMIN");
        User teacher = activeUser("teacher@edurite.com", "+26770000101", "ROLE_TEACHER");
        User schoolStudent = activeUser("schoolstudent@edurite.com", "+26770000102", "ROLE_SCHOOL_STUDENT");

        when(userRepository.findByEmailIgnoreCase("schooladmin@edurite.com")).thenReturn(Optional.of(schoolAdmin));
        when(userRepository.findByEmailIgnoreCase("teacher@edurite.com")).thenReturn(Optional.of(teacher));
        when(userRepository.findByEmailIgnoreCase("schoolstudent@edurite.com")).thenReturn(Optional.of(schoolStudent));
        when(passwordEncoder.matches("School@123", "encoded-password")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(companyProfileRepository.findByUserId(any())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserId(any())).thenReturn(Optional.empty());
        when(jwtService.generateAccessToken(any(User.class), any(), eq(null), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(any(User.class))).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        AuthResponse schoolAdminResponse = authService.login(new com.edurite.auth.dto.LoginRequest("schooladmin@edurite.com", "School@123"));
        AuthResponse teacherResponse = authService.login(new com.edurite.auth.dto.LoginRequest("teacher@edurite.com", "School@123"));
        AuthResponse learnerResponse = authService.login(new com.edurite.auth.dto.LoginRequest("schoolstudent@edurite.com", "School@123"));

        assertThat(schoolAdminResponse.primaryRole()).isEqualTo("ROLE_SCHOOL_ADMIN");
        assertThat(teacherResponse.primaryRole()).isEqualTo("ROLE_TEACHER");
        assertThat(learnerResponse.primaryRole()).isEqualTo("ROLE_SCHOOL_STUDENT");
    }

    @Test
    void googleStudentSignInCreatesStudentAccountWhenEmailIsNew() {
        Role studentRole = new Role();
        studentRole.setName("ROLE_STUDENT");

        when(googleTokenVerifierService.verifyIdToken("student-google-token"))
                .thenReturn(new GoogleIdentity("Google.Student@Example.com", "Google", "Student", "Google Student"));
        when(userRepository.findByEmailIgnoreCase("google.student@example.com")).thenReturn(Optional.empty());
        when(userRepository.existsByEmailIgnoreCase("google.student@example.com")).thenReturn(false);
        when(roleRepository.findByName("ROLE_STUDENT")).thenReturn(Optional.of(studentRole));
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-google-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            if (user.getId() == null) {
                user.setId(UUID.randomUUID());
            }
            return user;
        });
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(companyProfileRepository.findByUserId(any())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserId(any())).thenReturn(Optional.empty());
        when(jwtService.generateAccessToken(any(User.class), any(), eq(null), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(any(User.class))).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.loginWithGoogle(new GoogleLoginRequest("student-google-token", "STUDENT", true));

        assertThat(response.primaryRole()).isEqualTo("ROLE_STUDENT");
        assertThat(response.user().email()).isEqualTo("google.student@example.com");
        verify(studentProfileRepository).save(any(StudentProfile.class));
        verify(companyProfileRepository, never()).save(any(CompanyProfile.class));
    }

    @Test
    void googleCompanySignInCreatesPendingCompanyAccountWhenEmailIsNew() {
        Role companyRole = new Role();
        companyRole.setName("ROLE_COMPANY");
        AtomicReference<CompanyProfile> savedCompanyProfile = new AtomicReference<>();

        when(googleTokenVerifierService.verifyIdToken("company-google-token"))
                .thenReturn(new GoogleIdentity("Company.Owner@Example.com", "Company", "Owner", "Example Company"));
        when(userRepository.findByEmailIgnoreCase("company.owner@example.com")).thenReturn(Optional.empty());
        when(userRepository.existsByEmailIgnoreCase("company.owner@example.com")).thenReturn(false);
        when(roleRepository.findByName("ROLE_COMPANY")).thenReturn(Optional.of(companyRole));
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-google-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            if (user.getId() == null) {
                user.setId(UUID.randomUUID());
            }
            return user;
        });
        when(companyProfileRepository.save(any(CompanyProfile.class))).thenAnswer(invocation -> {
            CompanyProfile profile = invocation.getArgument(0);
            savedCompanyProfile.set(profile);
            return profile;
        });
        when(companyProfileRepository.findByUserId(any()))
                .thenAnswer(invocation -> Optional.ofNullable(savedCompanyProfile.get()));
        when(studentProfileRepository.findByUserId(any())).thenReturn(Optional.empty());
        when(jwtService.generateAccessToken(any(User.class), any(), eq("PENDING"), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(any(User.class))).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.loginWithGoogle(new GoogleLoginRequest("company-google-token", "COMPANY", true));

        assertThat(response.primaryRole()).isEqualTo("ROLE_COMPANY");
        assertThat(response.approvalStatus()).isEqualTo("PENDING");
        assertThat(response.user().email()).isEqualTo("company.owner@example.com");
        assertThat(savedCompanyProfile.get()).isNotNull();
        assertThat(savedCompanyProfile.get().getOfficialEmail()).isEqualTo("company.owner@example.com");
        assertThat(savedCompanyProfile.get().getStatus()).isEqualTo(CompanyApprovalStatus.PENDING);
        assertThat(savedCompanyProfile.get().isEmailVerified()).isTrue();
        verify(studentProfileRepository, never()).save(any(StudentProfile.class));
    }

    @Test
    void loginWithPhoneIdentifierResolvesUserByPhone() {
        String email = "student@login-phone.com";
        String phone = "+26770000031";
        User user = activeStudent(email, phone);

        when(userRepository.findByEmailIgnoreCase(phone)).thenReturn(Optional.empty());
        when(userRepository.findByPhoneNumber(phone)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("StrongPass@123", "encoded-password")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(companyProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(jwtService.generateAccessToken(eq(user), any(), eq(null), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.login(new com.edurite.auth.dto.LoginRequest(phone, "StrongPass@123"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        verify(passwordEncoder).matches("StrongPass@123", "encoded-password");
        verify(userRepository).findByEmailIgnoreCase(phone);
        verify(userRepository).findByPhoneNumber(phone);
    }

    @Test
    void loginWithUniqueEmailLocalPartUsernameSucceeds() {
        User user = activeStudent("student@school.com", "+26770000030");

        when(userRepository.findByEmailIgnoreCase("student")).thenReturn(Optional.empty());
        when(userRepository.findAllByEmailLocalPart("student")).thenReturn(List.of(user));
        when(passwordEncoder.matches("StrongPass@123", "encoded-password")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(companyProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(jwtService.generateAccessToken(eq(user), any(), eq(null), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);

        AuthResponse response = authService.login(new com.edurite.auth.dto.LoginRequest("student", "StrongPass@123"));

        assertThat(response.accessToken()).isEqualTo("access-token");
        verify(userRepository).findAllByEmailLocalPart("student");
        verify(passwordEncoder).matches("StrongPass@123", "encoded-password");
    }

    @Test
    void loginWithInvalidCredentialsDoesNotSendOtp() {
        User user = activeStudent("bad@example.com", "+26770000032");

        when(userRepository.findByEmailIgnoreCase("bad@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "encoded-password")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new com.edurite.auth.dto.LoginRequest("bad@example.com", "wrong")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid password.");

        verify(otpService, never()).sendVerificationOtp(anyString());
        verify(otpService, never()).sendPasswordResetOtp(anyString());
    }

    @Test
    void loginWithAmbiguousLocalPartFails() {
        User first = activeStudent("student@school1.com", "+26770000040");
        User second = activeStudent("student@school2.com", "+26770000041");

        when(userRepository.findByEmailIgnoreCase("student")).thenReturn(Optional.empty());
        when(userRepository.findAllByEmailLocalPart("student")).thenReturn(List.of(first, second));

        assertThatThrownBy(() -> authService.login(new com.edurite.auth.dto.LoginRequest("student", "StrongPass@123")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void forgotPasswordEmailIdentifierUsesEmailRecoveryWithoutPhoneLookup() {
        var recovery = org.mockito.Mockito.mock(com.edurite.auth.service.EmailPasswordRecoveryService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(authService, "emailPasswordRecoveryService", recovery);
        when(recovery.requestOtp("forgot@example.com")).thenReturn(java.util.concurrent.CompletableFuture.completedFuture(null));
        VerificationStatusResponse response = authService.requestPasswordResetOtp(new ForgotPasswordOtpRequest("forgot@example.com"));
        assertThat(response.message()).isEqualTo(com.edurite.auth.service.EmailPasswordRecoveryService.REQUEST_MESSAGE);
        verify(recovery).requestOtp("forgot@example.com");
        verify(otpService, never()).sendPasswordResetOtp(anyString());
        verify(userRepository, never()).findByPhoneNumber(anyString());
    }

    @Test
    void emailPasswordResetSupportsLoginUsingNewPasswordOnly() {
        String email = "email-reset-login@example.com";
        User user = activeStudent(email, null);
        var encoder = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(4);
        user.setPasswordHash(encoder.encode("OldStrong@123"));
        var records = org.mockito.Mockito.mock(com.edurite.auth.repository.EmailPasswordResetRepository.class);
        var ses = org.mockito.Mockito.mock(software.amazon.awssdk.services.sesv2.SesV2Client.class);
        var record = new com.edurite.auth.entity.EmailPasswordReset(); record.setUserId(user.getId());
        when(userRepository.lockForEmailVerification(email)).thenReturn(Optional.of(user));
        when(records.findByUserId(user.getId())).thenReturn(Optional.of(record));
        var recovery = new com.edurite.auth.service.EmailPasswordRecoveryService(userRepository, records, encoder, ses, "info@edurite.co.za");
        recovery.requestOtp(email);
        var sent = ArgumentCaptor.forClass(software.amazon.awssdk.services.sesv2.model.SendEmailRequest.class);
        verify(ses).sendEmail(sent.capture());
        String code = sent.getValue().content().simple().body().text().data().split("code is: ")[1].substring(0, 6);
        String token = recovery.verify(email, code);
        recovery.reset(email, token, "NewStrong@123");
        when(userRepository.findByEmailIgnoreCase(email)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(anyString(), anyString())).thenAnswer(i -> encoder.matches(i.getArgument(0), i.getArgument(1)));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        when(companyProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(studentProfileRepository.findByUserId(user.getId())).thenReturn(Optional.empty());
        when(jwtService.generateAccessToken(eq(user), any(), eq(null), eq("BASIC"))).thenReturn("access-token");
        when(jwtService.generateRefreshToken(user)).thenReturn("refresh-token");
        when(jwtService.accessTokenExpirationSeconds()).thenReturn(3600L);
        assertThatThrownBy(() -> authService.login(new com.edurite.auth.dto.LoginRequest(email, "OldStrong@123"))).isInstanceOf(InvalidCredentialsException.class);
        assertThat(authService.login(new com.edurite.auth.dto.LoginRequest(email, "NewStrong@123")).accessToken()).isEqualTo("access-token");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"ROLE_STUDENT", "ROLE_COMPANY", "ROLE_SCHOOL_ADMIN", "ROLE_TEACHER", "ROLE_SCHOOL_STUDENT", "ROLE_ADMIN", "ROLE_DISTRICT_ADMIN", "ROLE_DISTRICT_DIRECTOR", "ROLE_CIRCUIT_MANAGER", "ROLE_SUBJECT_ADVISOR", "ROLE_SUPER_ADMIN"})
    void emailResetSupportsExistingRolesWithoutPhone(String role) {
        User user = activeUser("reset-role@example.com", null, role);
        String code = prepareEmailRecovery(user);
        var response = authService.resetPasswordWithOtp(new ResetPasswordWithOtpRequest(user.getEmail(), code, "NewStrong@123"));
        assertThat(response.message()).contains("Password reset complete");
        assertThat(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().matches("NewStrong@123", user.getPasswordHash())).isTrue();
        assertThat(user.getTokenVersion()).isEqualTo(1);
        assertThat(user.getRoles()).extracting(Role::getName).containsExactly(role);
        verify(otpService, never()).verifyPasswordResetOtp(anyString(), anyString());
        assertThatThrownBy(() -> authService.resetPasswordWithOtp(new ResetPasswordWithOtpRequest(user.getEmail(), code, "Another@123")))
                .isInstanceOf(InvalidOtpException.class);
    }

    @Test
    void emailResetAlsoWorksWhenAccountHasPhoneNumber() {
        User user = activeStudent("with-phone@example.com", "+26770000023");
        String code = prepareEmailRecovery(user);
        authService.resetPasswordWithOtp(new ResetPasswordWithOtpRequest(user.getEmail(), code, "NewStrong@123"));
        assertThat(user.getPhoneNumber()).isEqualTo("+26770000023");
        verify(otpService, never()).sendPasswordResetOtp(anyString());
    }

    @Test
    void emailResetRejectsOldRefreshTokenAndAllowsNewlyIssuedToken() {
        User user = activeStudent("revoke-refresh@example.com", null);
        String code = prepareEmailRecovery(user);
        var realJwt = new com.edurite.security.service.JwtService("test-only-secret-that-is-at-least-32-bytes-long", 3600, 604800);
        org.springframework.test.util.ReflectionTestUtils.setField(authService, "jwtService", realJwt);
        String previous = realJwt.generateRefreshToken(user);
        authService.resetPasswordWithOtp(new ResetPasswordWithOtpRequest(user.getEmail(), code, "NewStrong@123"));
        when(userRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        assertThatThrownBy(() -> authService.refresh(previous)).isInstanceOf(InvalidCredentialsException.class);
        String fresh = realJwt.generateRefreshToken(user);
        assertThat(authService.refresh(fresh).accessToken()).isNotBlank();
    }

    @Test
    void devPasswordRepairEndpointCanResetKnownAccountPassword() {
        User user = activeStudent("repair@example.com", "+26770000024");

        when(userRepository.findByEmailIgnoreCase("repair@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("Repair@1234")).thenReturn("repair-encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VerificationStatusResponse response = authService.resetPasswordForDev(new DevPasswordResetRequest("repair@example.com", "Repair@1234"));

        assertThat(response.message()).isEqualTo("Password updated");
        assertThat(user.getPasswordHash()).isEqualTo("repair-encoded-password");
    }

    @Test
    void devPasswordRepairCannotResetAdministratorCredentials() {
        User user = activeStudent("admin-recovery@example.test", "+26770000029");
        var role = new com.edurite.user.entity.Role(); role.setName("ROLE_ADMIN"); user.getRoles().add(role);
        when(userRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
        String original = user.getPasswordHash();
        assertThatThrownBy(() -> authService.resetPasswordForDev(new DevPasswordResetRequest(user.getEmail(), "Attempted-reset!")))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("secure administrator password recovery");
        assertThat(user.getPasswordHash()).isEqualTo(original);
        org.mockito.Mockito.verify(userRepository, org.mockito.Mockito.never()).save(any(User.class));
    }

    @Test
    void resetPasswordFailsWhenEmailOtpIsInvalid() {
        User user = activeStudent("reset-invalid@example.com", null);
        String code = prepareEmailRecovery(user);
        String wrong = code.equals("000000") ? "111111" : "000000";
        String originalHash = user.getPasswordHash();
        assertThatThrownBy(() -> authService.resetPasswordWithOtp(
                new ResetPasswordWithOtpRequest(user.getEmail(), wrong, "NewStrong@123")))
                .isInstanceOf(InvalidOtpException.class).hasMessageContaining("Invalid or expired");
        assertThat(user.getPasswordHash()).isEqualTo(originalHash);
        assertThat(user.getTokenVersion()).isZero();
        verify(userRepository, never()).save(any(User.class));
    }

    private String prepareEmailRecovery(User user) {
        var encoder = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(4);
        user.setPasswordHash(encoder.encode("OldStrong@123"));
        var records = org.mockito.Mockito.mock(com.edurite.auth.repository.EmailPasswordResetRepository.class);
        var ses = org.mockito.Mockito.mock(software.amazon.awssdk.services.sesv2.SesV2Client.class);
        var record = new com.edurite.auth.entity.EmailPasswordReset(); record.setUserId(user.getId());
        when(userRepository.lockForEmailVerification(user.getEmail())).thenReturn(Optional.of(user));
        when(records.findByUserId(user.getId())).thenReturn(Optional.of(record));
        var recovery = new com.edurite.auth.service.EmailPasswordRecoveryService(userRepository, records, encoder, ses, "info@edurite.co.za");
        org.springframework.test.util.ReflectionTestUtils.setField(authService, "emailPasswordRecoveryService", recovery);
        recovery.requestOtp(user.getEmail());
        var sent = ArgumentCaptor.forClass(software.amazon.awssdk.services.sesv2.model.SendEmailRequest.class);
        verify(ses).sendEmail(sent.capture());
        return sent.getValue().content().simple().body().text().data().split("code is: ")[1].substring(0, 6);
    }

    private StudentRegisterRequest studentRequest(String email, String phone) {
        return new StudentRegisterRequest(
                "Student Example",
                "Student",
                "Example",
                "Engineering",
                "Gaborone",
                phone,
                LocalDate.of(2005, 1, 2),
                "Female",
                "High School",
                true,
                "v1.0",
                email,
                "StrongPass@123"
        );
    }

    private User activeStudent(String email, String phone) {
        return activeUser(email, phone, "ROLE_STUDENT");
    }

    private User activeUser(String email, String phone, String roleName) {
        Role role = new Role();
        role.setName(roleName);

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        user.setPhoneNumber(phone);
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(true);
        user.setPasswordHash("encoded-password");
        user.setFirstName("Student");
        user.setLastName("Example");
        user.getRoles().add(role);
        lenient().when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        return user;
    }
}

