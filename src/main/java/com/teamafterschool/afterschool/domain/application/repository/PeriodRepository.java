package com.teamafterschool.afterschool.domain.application.repository;

import com.teamafterschool.afterschool.domain.application.entity.Period;
import com.teamafterschool.afterschool.domain.application.entity.PeriodType;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PeriodRepository extends JpaRepository<Period, PeriodType> {
}
