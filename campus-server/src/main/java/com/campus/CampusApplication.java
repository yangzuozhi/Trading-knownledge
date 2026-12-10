package com.campus;

import org.springframework.boot.SpringApplication;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan({
        "com.campus.module.auth",
        "com.campus.module.material",
        "com.campus.module.audit",
        "com.campus.module.textbook",
        "com.campus.module.learning",
        "com.campus.module.points",
        "com.campus.module.agent",
        "com.campus.module.media",
        "com.campus.module.teach", "com.campus.module.member", "com.campus.module.creation",
        "com.campus.module.teaching", "com.campus.module.learn", "com.campus.module.ai"
})
public class CampusApplication {
    public static void main(String[] args) {
        SpringApplication.run(CampusApplication.class, args);
    }
}
