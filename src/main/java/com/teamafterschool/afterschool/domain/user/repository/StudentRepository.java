package com.teamafterschool.afterschool.domain.user.repository;

import com.teamafterschool.afterschool.domain.user.entity.StudentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentRepository extends JpaRepository<StudentEntity, Long> {

}
