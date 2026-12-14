package com.teamafterschool.afterschool;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "jwt.secret=test-secret-key-must-be-at-least-256-bits-long-0123456789")
class AfterschoolApplicationTests {

    @Test
    void contextLoads() {
    }

}
