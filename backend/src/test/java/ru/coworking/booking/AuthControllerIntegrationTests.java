package ru.coworking.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ru.coworking.booking.domain.Role;
import ru.coworking.booking.domain.User;
import ru.coworking.booking.repository.UserRepository;

/**
 * Проверяет FR-1 и сценарий US-1 через обычные HTTP-эндпоинты.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerIntegrationTests {

    private static final String EMAIL = "anna@example.com";
    private static final String PASSWORD = "Secret123!";
    private static final String FULL_NAME = "Анна Смирнова";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
    }

    @Test
    void registerReturnsTokenAndStoresOnlyBcryptHash() throws Exception {
        MvcResult result = register(EMAIL);

        assertEquals(201, result.getResponse().getStatus());
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        String token = body.path("token").asText();
        assertTrue(token.length() > 20);
        String header = new String(Base64.getUrlDecoder().decode(token.split("\\.")[0]),
                StandardCharsets.UTF_8);
        assertTrue(header.contains("\"HS256"));
        assertEquals(EMAIL, body.path("user").path("email").asText());
        assertEquals("EMPLOYEE", body.path("user").path("role").asText());

        User saved = userRepository.findByEmail(EMAIL).orElseThrow();
        assertTrue(saved.getPasswordHash().startsWith("$2"));
        assertTrue(!saved.getPasswordHash().contains(PASSWORD));
    }

    @Test
    void loginReturnsTokenForValidCredentials() throws Exception {
        register(EMAIL);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"anna@example.com","password":"Secret123!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value(EMAIL))
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(body.path("token").asText().length() > 20);
    }

    @Test
    void loginRejectsWrongPassword() throws Exception {
        register(EMAIL);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"anna@example.com","password":"WrongPassword1"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void registerRejectsDuplicateEmail() throws Exception {
        register(EMAIL);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(EMAIL)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        assertEquals(1, userRepository.count());
    }

    @Test
    void registerRejectsShortPassword() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"short@example.com","password":"12345","fullName":"Short"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        assertEquals(0, userRepository.count());
    }

    @Test
    void adminTokenIsRejectedOnEmployeeOperation() throws Exception {
        userRepository.save(new User("admin@example.com",
                passwordEncoder.encode(PASSWORD),
                "Администратор", Role.ADMIN));

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@example.com","password":"Secret123!"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(login.getResponse().getContentAsString())
                .path("token").asText();

        mockMvc.perform(post("/api/v1/bookings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomId":1,"date":"2026-12-10","timeFrom":"10:00:00+03:00","timeTo":"12:00:00+03:00"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private MvcResult register(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody(email)))
                .andReturn();
    }

    private static String registerBody(String email) {
        return """
                {"email":"%s","password":"%s","fullName":"%s"}
                """.formatted(email, PASSWORD, FULL_NAME);
    }
}
