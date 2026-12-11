package ru.coworking.booking.config;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import ru.coworking.booking.domain.Booking;
import ru.coworking.booking.domain.BookingStatus;
import ru.coworking.booking.domain.Role;
import ru.coworking.booking.domain.Room;
import ru.coworking.booking.domain.User;
import ru.coworking.booking.repository.BookingRepository;
import ru.coworking.booking.repository.RoomRepository;
import ru.coworking.booking.repository.UserRepository;

/**
 * Демонстрационные данные для показа обязательных сценариев на защите.
 *
 * <p>Включается свойством {@code app.demo-data.enabled} (по умолчанию включено для
 * локального запуска и выключено в тестах). Заполняет базу только тогда, когда
 * пользователей ещё нет, поэтому повторный запуск данные не дублирует.</p>
 *
 * <p>Данные: четыре комнаты, сотрудник и администратор с паролем {@code Secret123!},
 * подтверждённая бронь «Альфы» на завтра с 10:00 до 12:00 и заявка сотрудника на
 * «Бету» с 14:00 до 15:00.</p>
 */
@Component
@ConditionalOnProperty(name = "app.demo-data.enabled", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {

    public static final String DEMO_PASSWORD = "Secret123!";

    private static final ZoneOffset OFFSET = ZoneOffset.ofHours(3);

    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final BookingRepository bookingRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoDataInitializer(UserRepository userRepository, RoomRepository roomRepository,
                               BookingRepository bookingRepository,
                               PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roomRepository = roomRepository;
        this.bookingRepository = bookingRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0 || roomRepository.count() > 0) {
            return;
        }

        Room alfa = roomRepository.save(new Room("Альфа", 4, "projector, whiteboard", false));
        Room beta = roomRepository.save(new Room("Бета", 6, "projector", false));
        roomRepository.save(new Room("Гамма", 10, "whiteboard, video", false));
        roomRepository.save(new Room("Дельта", 2, "monitor", false));

        User employee = userRepository.save(new User("employee@example.com",
                passwordEncoder.encode(DEMO_PASSWORD), "Анна Смирнова", Role.EMPLOYEE));
        userRepository.save(new User("admin@example.com",
                passwordEncoder.encode(DEMO_PASSWORD), "Игорь Петров", Role.ADMIN));

        LocalDate tomorrow = LocalDate.now().plusDays(1);
        bookingRepository.save(new Booking(employee, alfa, at(tomorrow, LocalTime.of(10, 0)),
                at(tomorrow, LocalTime.of(12, 0)), BookingStatus.CONFIRMED));
        bookingRepository.save(new Booking(employee, beta, at(tomorrow, LocalTime.of(14, 0)),
                at(tomorrow, LocalTime.of(15, 0)), BookingStatus.PENDING));
    }

    private static OffsetDateTime at(LocalDate date, LocalTime time) {
        return OffsetDateTime.of(date, time, OFFSET);
    }
}
