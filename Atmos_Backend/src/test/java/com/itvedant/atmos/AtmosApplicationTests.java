package com.itvedant.atmos;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Always the built-in database, even when .env points at a real one
@SpringBootTest(properties = {"DB_URL=jdbc:h2:mem:context;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=USER", "DB_USERNAME=sa", "DB_PASSWORD="})
class AtmosApplicationTests {

    @Test
    void contextLoads() {
    }

}
