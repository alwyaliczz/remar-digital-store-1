
package com.digitalstore;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "crm.enabled=false")
@ActiveProfiles("test")
class DigitalStoreApplicationTests {

    @Test
    void contextLoads() {
        // Проверяем успешный запуск Spring ApplicationContext.
    }
}
