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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/periods")
@RequiredArgsConstructor
public class AdminPeriodController {

    private final PeriodService periodService;

    @PutMapping("/{type}")
    public ResponseEntity<ApiResponse<PeriodResponse>> setPeriod(
            @PathVariable PeriodType type,
            @Valid @RequestBody PeriodRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(periodService.setPeriod(type, request)));
    }

    @PostMapping("/{type}/open")
    public ResponseEntity<ApiResponse<PeriodResponse>> openPeriod(
            @PathVariable PeriodType type,
            @Valid @RequestBody OpenPeriodRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(periodService.openPeriod(type, request)));
    }

    @PostMapping("/{type}/close")
    public ResponseEntity<ApiResponse<PeriodResponse>> closePeriod(
            @PathVariable PeriodType type
    ) {
        return ResponseEntity.ok(ApiResponse.ok(periodService.closePeriod(type)));
    }
}
