package com.teamafterschool.afterschool.domain.user.entity;

import com.teamafterschool.afterschool.global.common.BaseEntity;
import jakarta.persistence.*;

@Entity
public class TeacherEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private Role role;
}
