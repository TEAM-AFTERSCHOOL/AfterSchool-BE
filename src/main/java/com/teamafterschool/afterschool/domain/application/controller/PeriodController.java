package com.teamafterschool.afterschool.domain.application.controller;

import com.teamafterschool.afterschool.domain.application.dto.OpenPeriodRequest;
import com.teamafterschool.afterschool.domain.application.dto.PeriodRequest;
import com.teamafterschool.afterschool.domain.application.dto.PeriodResponse;
import com.teamafterschool.afterschool.domain.application.entity.PeriodType;
import com.teamafterschool.afterschool.domain.application.service.PeriodService;
import com.teamafterschool.afterschool.global.common.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PeriodController {

    private final PeriodService periodService;

    @GetMapping("/periods/{type}")
    public ResponseEntity<ApiResponse<PeriodResponse>> getPeriod(
            @PathVariable PeriodType type
    ) {
        return ResponseEntity.ok(ApiResponse.ok(periodService.getPeriod(type)));
    }

    // 어드민 권한은 SecurityConfig의 /api/v1/admin/** 경로 규칙으로 검사하므로 경로에 /admin이 있어야 한다.
    @PutMapping("/admin/periods/{type}")
    public ResponseEntity<ApiResponse<PeriodResponse>> setPeriod(
            @PathVariable PeriodType type,
            @Valid @RequestBody PeriodRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(periodService.setPeriod(type, request)));
    }

    @PostMapping("/admin/periods/{type}/open")
    public ResponseEntity<ApiResponse<PeriodResponse>> openPeriod(
            @PathVariable PeriodType type,
            @Valid @RequestBody OpenPeriodRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(periodService.openPeriod(type, request)));
    }

    @PostMapping("/admin/periods/{type}/close")
    public ResponseEntity<ApiResponse<PeriodResponse>> closePeriod(
            @PathVariable PeriodType type
    ) {
        return ResponseEntity.ok(ApiResponse.ok(periodService.closePeriod(type)));
    }
}
