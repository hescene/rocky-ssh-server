package cn.syo.domain.user.model.vo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserAuthPropertiesTest {

    @Test
    void toStringOmitsJwtSecret() {
        UserAuthProperties properties = new UserAuthProperties();
        properties.setJwtSecret("unit-test-only-value");

        String text = properties.toString();

        assertFalse(text.contains("unit-test-only-value"), "toString 不得包含签名密钥");
        assertFalse(text.contains("jwtSecret"));
        assertTrue(text.contains("accessMinutes=30"));
        assertEquals("unit-test-only-value", properties.getJwtSecret());
    }
}
