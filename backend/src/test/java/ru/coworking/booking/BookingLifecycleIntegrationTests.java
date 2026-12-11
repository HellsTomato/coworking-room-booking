package ru.coworking.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import ru.coworking.booking.domain.Booking;
import ru.coworking.booking.domain.BookingStatus;
import ru.coworking.booking.domain.Role;
import ru.coworking.booking.domain.Room;
import ru.coworking.booking.domain.User;
import ru.coworking.booking.repository.BookingRepository;
import ru.coworking.booking.repository.RoomRepository;
import ru.coworking.booking.repository.UserRepository;

/**
 * Проверяет FR-4 (отмена собственной брони, US-4) и FR-6 (список броней, US-6).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookingLifecycleIntegrationTests {

    private static final LocalDate DAY = LocalDate.now().plusDays(4);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Room room;
    private User owner;
    private User stranger;
    private String ownerToken;
    private String strangerToken;

    @BeforeEach
    void setUp() throws Exception {
        bookingRepository.deleteAll();
        roomRepository.deleteAll();
        userRepository.deleteAll();
        room = roomRepository.save(new Room("Альфа", 4, "projector", false));
        owner = userRepository.save(new User("owner@example.com",
                passwordEncoder.encode("Secret123!"), "Владелец", Role.EMPLOYEE));
        stranger = userRepository.save(new User("stranger@example.com",
                passwordEncoder.encode("Secret123!"), "Посторонний", Role.EMPLOYEE));
        ownerToken = login("owner@example.com");
        strangerToken = login("stranger@example.com");
    }

    @Test
    void cancelsOwnPendingBooking() throws Exception {
        Booking booking = bookingRepository.save(new Booking(owner, room,
                at(LocalTime.of(10, 0)), at(LocalTime.of(12, 0)), BookingStatus.PENDING));

        mockMvc.perform(patch("/api/v1/bookings/" + booking.getId() + "/cancel")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(BookingStatus.CANCELLED,
                bookingRepository.findById(booking.getId()).orElseThrow().getStatus());
    }

    @Test
    void rejectsCancellingForeignBooking() throws Exception {
        Booking booking = bookingRepository.save(new Booking(owner, room,
                at(LocalTime.of(10, 0)), at(LocalTime.of(12, 0)), BookingStatus.PENDING));

        mockMvc.perform(patch("/api/v1/bookings/" + booking.getId() + "/cancel")
                        .header("Authorization", "Bearer " + strangerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        assertEquals(BookingStatus.PENDING,
                bookingRepository.findById(booking.getId()).orElseThrow().getStatus());
    }

    @Test
    void rejectsCancellingStartedBooking() throws Exception {
        Booking booking = bookingRepository.save(new Booking(owner, room,
                OffsetDateTime.now(ZoneOffset.ofHours(3)).minusHours(2),
                OffsetDateTime.now(ZoneOffset.ofHours(3)).minusHours(1),
                BookingStatus.CONFIRMED));

        mockMvc.perform(patch("/api/v1/bookings/" + booking.getId() + "/cancel")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOKING_ALREADY_STARTED"));

        assertEquals(BookingStatus.CONFIRMED,
                bookingRepository.findById(booking.getId()).orElseThrow().getStatus());
    }

    @Test
    void rejectsCancellingAlreadyCancelledBooking() throws Exception {
        Booking booking = bookingRepository.save(new Booking(owner, room,
                at(LocalTime.of(10, 0)), at(LocalTime.of(12, 0)), BookingStatus.CANCELLED));

        mockMvc.perform(patch("/api/v1/bookings/" + booking.getId() + "/cancel")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOKING_NOT_CANCELLABLE"));
    }

    @Test
    void returnsActiveAndHistoryScopes() throws Exception {
        bookingRepository.save(new Booking(owner, room,
                at(LocalTime.of(10, 0)), at(LocalTime.of(12, 0)), BookingStatus.PENDING));
        bookingRepository.save(new Booking(owner, room,
                at(LocalTime.of(13, 0)), at(LocalTime.of(14, 0)), BookingStatus.CANCELLED));

        mockMvc.perform(get("/api/v1/bookings/me").param("scope", "active")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        mockMvc.perform(get("/api/v1/bookings/me").param("scope", "history")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("CANCELLED"));
    }

    @Test
    void rejectsUnknownScope() throws Exception {
        mockMvc.perform(get("/api/v1/bookings/me").param("scope", "everything")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void cancelRequiresToken() throws Exception {
        Booking booking = bookingRepository.save(new Booking(owner, room,
                at(LocalTime.of(10, 0)), at(LocalTime.of(12, 0)), BookingStatus.PENDING));

        mockMvc.perform(patch("/api/v1/bookings/" + booking.getId() + "/cancel"))
                .andExpect(status().isUnauthorized());
    }

    private OffsetDateTime at(LocalTime time) {
        return OffsetDateTime.of(DAY, time, ZoneOffset.ofHours(3));
    }

    private String login(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Secret123!"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("token").asText();
    }
}
