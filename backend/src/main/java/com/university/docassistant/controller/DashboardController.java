package com.university.docassistant.controller;

import com.university.docassistant.dto.DashboardDtos.TeacherSummary;
import com.university.docassistant.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    /** The teacher's and the dean's office's dashboard cards; 403 for a student. */
    @GetMapping("/teacher-summary")
    public TeacherSummary teacherSummary(@AuthenticationPrincipal UserDetails principal) {
        return dashboardService.teacherSummary(principal.getUsername());
    }
}
