package ru.coworking.booking.web;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ru.coworking.booking.service.RoomService;

/** Каталог комнат: FR-2, US-2 и US-5. */
@RestController
@RequestMapping("/api/v1/rooms")
public class RoomController {

    private static final String ADMIN_ROLE = "ROLE_ADMIN";

    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @GetMapping
    public List<RoomResponse> list(
            @RequestParam(required = false) Integer capacity,
            @RequestParam(required = false) String equipment,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            Authentication authentication) {
        if (includeArchived && !isAdmin(authentication)) {
            throw new ApiRequestException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Admin role required to list archived rooms");
        }
        return roomService.search(capacity, equipment, from, to, includeArchived).stream()
                .map(RoomResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public RoomResponse get(@PathVariable Long id) {
        return RoomResponse.from(roomService.get(id));
    }

    private static boolean isAdmin(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (ADMIN_ROLE.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }
}
