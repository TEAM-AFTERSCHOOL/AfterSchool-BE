package com.teamafterschool.afterschool.domain.user.repository;

import com.teamafterschool.afterschool.domain.user.entity.TeacherEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TeacherRepository extends JpaRepository<TeacherEntity, Long> {

    Optional<TeacherEntity> findByEmail(String email);
}
