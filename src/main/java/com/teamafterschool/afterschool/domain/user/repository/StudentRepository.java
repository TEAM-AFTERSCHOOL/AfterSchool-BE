package com.teamafterschool.afterschool.domain.user.repository;

import com.teamafterschool.afterschool.domain.user.entity.StudentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StudentRepository extends JpaRepository<StudentEntity, Long> {

    Optional<StudentEntity> findByStudentNumber(String studentNumber);
}
