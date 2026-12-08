package com.specmatch.core.organization;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class SlugGeneratorTest {

    @ParameterizedTest
    @CsvSource({
            "'Acme Retail Pvt. Ltd.', acme-retail-pvt-ltd",
            "'  Café Déjà Vu  ', cafe-deja-vu",
            "'!!!', org",
            "'Support@Scale 2026', support-scale-2026"
    })
    void slugifiesOrganizationNames(String name, String expected) {
        assertThat(SlugGenerator.slugify(name)).isEqualTo(expected);
    }
}
