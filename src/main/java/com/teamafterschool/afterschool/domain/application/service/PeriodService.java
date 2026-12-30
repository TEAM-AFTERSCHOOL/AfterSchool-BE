package com.teamafterschool.afterschool.domain.application.service;

import com.teamafterschool.afterschool.domain.application.dto.OpenPeriodRequest;
import com.teamafterschool.afterschool.domain.application.dto.PeriodRequest;
import com.teamafterschool.afterschool.domain.application.dto.PeriodResponse;
import com.teamafterschool.afterschool.domain.application.entity.Period;
import com.teamafterschool.afterschool.domain.application.entity.PeriodType;
import com.teamafterschool.afterschool.domain.application.repository.PeriodRepository;
import com.teamafterschool.afterschool.global.exception.BusinessException;
import com.teamafterschool.afterschool.global.exception.ErrorCode;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

@Service
@RequiredArgsConstructor
public class PeriodService {

    private final PeriodRepository periodRepository;
    private final Clock clock;
    private final TransactionOperations transactionOperations;

    @Transactional(readOnly = true)
    public PeriodResponse getPeriod(PeriodType type) {
        Period period = periodRepository.findById(type)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERIOD_NOT_SET));
        return PeriodResponse.of(period, LocalDateTime.now(clock));
    }

    public PeriodResponse setPeriod(PeriodType type, PeriodRequest request) {
        Period period = upsert(type, request.startAt(), request.endAt());
        return PeriodResponse.of(period, LocalDateTime.now(clock));
    }

    public PeriodResponse openPeriod(PeriodType type, OpenPeriodRequest request) {
        if (request.endAt() == null) {
            throw new BusinessException(ErrorCode.MISSING_REQUIRED_FIELD);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Period period = upsert(type, now, request.endAt());
        return PeriodResponse.of(period, now);
    }

    @Transactional
    public PeriodResponse closePeriod(PeriodType type) {
        Period period = periodRepository.findById(type)
                .orElseThrow(() -> new BusinessException(ErrorCode.PERIOD_NOT_SET));
        LocalDateTime now = LocalDateTime.now(clock);
        period.close(now);
        return PeriodResponse.of(period, now);
    }

    // 동시 최초 INSERT 경합 시 한쪽 트랜잭션이 PK 충돌로 롤백되면 새 트랜잭션에서 재조회해 덮어쓴다.
    private Period upsert(PeriodType type, LocalDateTime startAt, LocalDateTime endAt) {
        try {
            return transactionOperations.execute(status -> upsertOnce(type, startAt, endAt));
        } catch (DataIntegrityViolationException e) {
            return transactionOperations.execute(status -> upsertOnce(type, startAt, endAt));
        }
    }

    private Period upsertOnce(PeriodType type, LocalDateTime startAt, LocalDateTime endAt) {
        return periodRepository.findById(type)
                .map(existing -> {
                    existing.update(startAt, endAt);
                    return existing;
                })
                .orElseGet(() -> periodRepository.save(Period.of(type, startAt, endAt)));
    }
}
