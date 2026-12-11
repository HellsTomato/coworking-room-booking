package ru.coworking.booking;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

import ru.coworking.booking.domain.Booking;
import ru.coworking.booking.domain.BookingStatus;
import ru.coworking.booking.domain.Room;
import ru.coworking.booking.domain.User;
import ru.coworking.booking.repository.BookingRepository;
import ru.coworking.booking.repository.RoomRepository;
import ru.coworking.booking.repository.UserRepository;

/**
 * Проверяет FR-3 и сценарий US-3 через реальный JWT, полученный входом.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookingControllerIntegrationTests {

    private static final String PASSWORD = "Secret123!";
    /** Дата всегда в будущем: сервер отклоняет прошедшие даты. */
    private static final LocalDate BOOKING_DATE = LocalDate.now().plusDays(7);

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

    private Room room;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        bookingRepository.deleteAll();
        roomRepository.deleteAll();
        userRepository.deleteAll();
        room = roomRepository.save(new Room("Room 12", 6, "projector", false));
        token = registerEmployee("employee@example.com");
    }

    @Test
    void createsPendingBookingAndPersistsIt() throws Exception {
        mockMvc.perform(post("/api/v1/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody("10:00:00+03:00", "12:00:00+03:00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDING")));

        Booking booking = bookingRepository.findAll().get(0);
        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertEquals(room.getId(), booking.getRoom().getId());
    }

    @Test
    void rejectsOverlappingConfirmedBooking() throws Exception {
        User user = userRepository.findByEmail("employee@example.com").orElseThrow();
        bookingRepository.save(new Booking(user, room,
                OffsetDateTime.parse(BOOKING_DATE + "T10:00:00+03:00"),
                OffsetDateTime.parse(BOOKING_DATE + "T12:00:00+03:00"),
                BookingStatus.CONFIRMED));

        mockMvc.perform(post("/api/v1/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody("11:00:00+03:00", "13:00:00+03:00")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code", is("BOOKING_TIME_CONFLICT")));

        assertEquals(1, bookingRepository.count());
    }

    @Test
    void rejectsBookingInThePast() throws Exception {
        mockMvc.perform(post("/api/v1/bookings")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"roomId":%d,"date":"%s","timeFrom":"10:00:00+03:00","timeTo":"12:00:00+03:00"}
                                """.formatted(room.getId(), LocalDate.now().minusDays(1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("VALIDATION_ERROR")));

        assertEquals(0, bookingRepository.count());
    }

    @Test
    void rejectsRequestWithoutToken() throws Exception {
        mockMvc.perform(post("/api/v1/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody("10:00:00+03:00", "12:00:00+03:00")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is("UNAUTHORIZED")));

        assertEquals(0, bookingRepository.count());
    }

    @Test
    void rejectsTamperedToken() throws Exception {
        String tampered = token.substring(0, token.length() - 2) + "xx";

        mockMvc.perform(post("/api/v1/bookings")
                        .header("Authorization", "Bearer " + tampered)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingBody("10:00:00+03:00", "12:00:00+03:00")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code", is("UNAUTHORIZED")));

        assertEquals(0, bookingRepository.count());
    }

    private String registerEmployee(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","fullName":"Employee"}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("token").asText();
    }

    private String bookingBody(String timeFrom, String timeTo) {
        return """
                {"roomId":%d,"date":"%s","timeFrom":"%s","timeTo":"%s"}
                """.formatted(room.getId(), BOOKING_DATE, timeFrom, timeTo);
    }
}
