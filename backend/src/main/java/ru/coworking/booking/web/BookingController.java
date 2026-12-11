package ru.coworking.booking.web;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import ru.coworking.booking.service.BookingService;

/** Операции бронирования: FR-3, FR-4, FR-6. */
@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse create(@Valid @RequestBody CreateBookingRequest request,
                                  Authentication authentication) {
        return BookingResponse.from(
                bookingService.create(request, authentication.getName()));
    }

    @PatchMapping("/{id}/cancel")
    public BookingResponse cancel(@PathVariable Long id, Authentication authentication) {
        return BookingResponse.from(bookingService.cancel(id, authentication.getName()));
    }

    @GetMapping("/me")
    public List<BookingResponse> myBookings(
            @RequestParam(defaultValue = "active") String scope,
            Authentication authentication) {
        return bookingService.myBookings(authentication.getName(), scope).stream()
                .map(BookingResponse::from)
                .toList();
    }
}
