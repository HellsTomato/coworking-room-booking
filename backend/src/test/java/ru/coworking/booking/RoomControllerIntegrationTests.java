package ru.coworking.booking;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import ru.coworking.booking.domain.Booking;
import ru.coworking.booking.domain.BookingStatus;
import ru.coworking.booking.domain.Role;
import ru.coworking.booking.domain.Room;
import ru.coworking.booking.domain.User;
import ru.coworking.booking.repository.BookingRepository;
import ru.coworking.booking.repository.RoomRepository;
import ru.coworking.booking.repository.UserRepository;

/**
 * Проверяет FR-2 и сценарий US-2: поиск комнат по вместимости, оборудованию и
 * доступности на выбранный интервал.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RoomControllerIntegrationTests {

    private static final LocalDate DAY = LocalDate.now().plusDays(5);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Room small;
    private Room large;
    private Room archived;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        roomRepository.deleteAll();
        userRepository.deleteAll();

        small = roomRepository.save(new Room("Альфа", 4, "projector, whiteboard", false));
        large = roomRepository.save(new Room("Гамма", 10, "projector, video", false));
        archived = roomRepository.save(new Room("Архив", 8, "projector", true));
    }

    @Test
    void returnsOnlyNonArchivedRoomsByDefault() throws Exception {
        mockMvc.perform(get("/api/v1/rooms").header("Authorization", "Bearer " + employeeToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.name == 'Архив')]").isEmpty());
    }

    @Test
    void filtersByCapacity() throws Exception {
        mockMvc.perform(get("/api/v1/rooms").param("capacity", "6")
                        .header("Authorization", "Bearer " + employeeToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Гамма"));
    }

    @Test
    void filtersByEquipment() throws Exception {
        mockMvc.perform(get("/api/v1/rooms").param("equipment", "whiteboard")
                        .header("Authorization", "Bearer " + employeeToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(small.getId()));
    }

    @Test
    void excludesRoomWithOverlappingBooking() throws Exception {
        User user = userRepository.save(new User("owner@example.com",
                passwordEncoder.encode("Secret123!"), "Владелец", Role.EMPLOYEE));
        bookingRepository.save(new Booking(user, small,
                at(LocalTime.of(10, 0)), at(LocalTime.of(12, 0)), BookingStatus.CONFIRMED));

        mockMvc.perform(get("/api/v1/rooms")
                        .param("from", DAY + "T11:00:00+03:00")
                        .param("to", DAY + "T13:00:00+03:00")
                        .header("Authorization", "Bearer " + employeeToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(large.getId()));
    }

    @Test
    void rejectsInvalidInterval() throws Exception {
        mockMvc.perform(get("/api/v1/rooms")
                        .param("from", DAY + "T13:00:00+03:00")
                        .param("to", DAY + "T11:00:00+03:00")
                        .header("Authorization", "Bearer " + employeeToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void archivedRoomsRequireAdminRole() throws Exception {
        mockMvc.perform(get("/api/v1/rooms").param("includeArchived", "true")
                        .header("Authorization", "Bearer " + employeeToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/rooms"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsRoomByIdAndNotFoundForUnknown() throws Exception {
        mockMvc.perform(get("/api/v1/rooms/" + large.getId())
                        .header("Authorization", "Bearer " + employeeToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Гамма"))
                .andExpect(jsonPath("$.capacity").value(10));

        mockMvc.perform(get("/api/v1/rooms/999999")
                        .header("Authorization", "Bearer " + employeeToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    private OffsetDateTime at(LocalTime time) {
        return OffsetDateTime.of(DAY, time, ZoneOffset.ofHours(3));
    }

    private String employeeToken() throws Exception {
        String body = """
                {"email":"user%s@example.com","password":"Secret123!","fullName":"Пользователь"}
                """.formatted(System.nanoTime());
        var result = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        return new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(result.getResponse().getContentAsString())
                .path("token").asText();
    }
}
