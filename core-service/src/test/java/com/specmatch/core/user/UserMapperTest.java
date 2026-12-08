package com.specmatch.core.user;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserMapperTest {

    @Test
    void phoneIsMaskedExceptLastFourDigits() {
        assertThat(UserMapper.maskPhone("+91 98765 43210")).isEqualTo("********3210");
    }

    @Test
    void missingPhoneStaysNull() {
        assertThat(UserMapper.maskPhone(null)).isNull();
        assertThat(UserMapper.maskPhone("  ")).isNull();
    }
}
