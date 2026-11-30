package com.university.docassistant.controller;

import com.university.docassistant.dto.CalendarDtos.CalendarResponse;
import com.university.docassistant.dto.CalendarDtos.SubscribeLinkResponse;
import com.university.docassistant.security.AccessControlService;
import com.university.docassistant.service.AuditService;
import com.university.docassistant.service.AuditTarget;
import com.university.docassistant.service.CalendarService;
import com.university.docassistant.service.CalendarTokenService;
import com.university.docassistant.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/**
 * US-21: the deadline calendar. Everything is for the logged-in user, except {@code /public/calendar/{token}.ics},
 * which SecurityConfig lets through without a login: the secret token is the access (a calendar app cannot log in).
 */
@RestController
@RequestMapping("/api/v1")
public class CalendarController {

    static final MediaType TEXT_CALENDAR = new MediaType("text", "calendar", StandardCharsets.UTF_8);
    static final String PUBLIC_PATH = "/api/v1/public/calendar/";

    private final CalendarService calendarService;
    private final CalendarTokenService tokenService;
    private final AccessControlService access;
    private final AuditService auditService;
    private final String publicUrl;

    public CalendarController(CalendarService calendarService, CalendarTokenService tokenService,
                              AccessControlService access, AuditService auditService,
                              @Value("${app.public-url:}") String publicUrl) {
        this.calendarService = calendarService;
        this.tokenService = tokenService;
        this.access = access;
        this.auditService = auditService;
        this.publicUrl = publicUrl == null ? "" : publicUrl.strip().replaceAll("/+$", "");
    }

    /** Deadlines from {@code from} to {@code to} (yyyy-MM-dd, both included); without them the current month. */
    @GetMapping("/calendar")
    public CalendarResponse calendar(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                     @AuthenticationPrincipal UserDetails principal) {
        return calendarService.calendar(principal.getUsername(), from, to);
    }

    /** The last month and the next six as an .ics file to import. */
    @GetMapping("/calendar.ics")
    public ResponseEntity<String> download(@AuthenticationPrincipal UserDetails principal) {
        return ics(calendarService.ics(principal.getUsername()), true);
    }

    /** The user's subscription link: created on the first call, the same one afterwards. */
    @GetMapping("/calendar/subscribe-link")
    public SubscribeLinkResponse subscribeLink(@AuthenticationPrincipal UserDetails principal) {
        User user = access.currentUser(principal.getUsername());
        return link(tokenService.getOrCreate(user.getId()));
    }

    /** A new subscription link; the old one answers 404 from now on. */
    @PostMapping("/calendar/subscribe-link/reset")
    public SubscribeLinkResponse resetLink(@AuthenticationPrincipal UserDetails principal) {
        User user = access.currentUser(principal.getUsername());
        String token = tokenService.reset(user.getId());
        auditService.record(user.getEmail(), AuditService.CALENDAR_LINK_RESET, "Новая ссылка на календарь",
                AuditTarget.user(user.getId()));
        return link(token);
    }

    /** No login: the token is the access. 404 for a token that is unknown or was reset. */
    @GetMapping("/public/calendar/{token}.ics")
    public ResponseEntity<String> subscription(@PathVariable String token) {
        return ics(calendarService.icsForUserId(tokenService.resolve(token)), false);
    }

    private SubscribeLinkResponse link(String token) {
        String base = publicUrl.isEmpty()
                ? ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString()
                : publicUrl;
        String url = base + PUBLIC_PATH + token + ".ics";
        return new SubscribeLinkResponse(url, url.replaceFirst("^https?://", "webcal://"));
    }

    private static ResponseEntity<String> ics(String body, boolean attachment) {
        ContentDisposition disposition = (attachment ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename("unidocs-deadlines.ics").build();
        return ResponseEntity.ok()
                .contentType(TEXT_CALENDAR)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .cacheControl(CacheControl.noStore())
                .body(body);
    }
}
