package com.hetav.ems.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Initials")
class InitialsTest {

    @Test
    @DisplayName("takes the first letter of the first and last name")
    void twoPartName() {
        assertThat(Initials.of("Casey Reyes")).isEqualTo("CR");
    }

    @Test
    @DisplayName("uses the last word for the second initial")
    void middleNamesAreSkipped() {
        assertThat(Initials.of("Ada Marie Lovelace")).isEqualTo("AL");
    }

    @Test
    @DisplayName("a single-word name gives one letter")
    void singleWordName() {
        assertThat(Initials.of("Prince")).isEqualTo("P");
    }

    @Test
    @DisplayName("output is uppercased regardless of input")
    void lowercaseIsUppercased() {
        assertThat(Initials.of("casey reyes")).isEqualTo("CR");
    }

    @Test
    @DisplayName("extra whitespace does not produce empty initials")
    void extraWhitespaceIsIgnored() {
        assertThat(Initials.of("  Casey   Reyes  ")).isEqualTo("CR");
    }

    @Test
    @DisplayName("blank input yields a placeholder rather than an empty avatar")
    void blankInputYieldsPlaceholder() {
        assertThat(Initials.of(null)).isEqualTo("?");
        assertThat(Initials.of("")).isEqualTo("?");
        assertThat(Initials.of("   ")).isEqualTo("?");
    }

    @Test
    @DisplayName("non-Latin names are handled without error")
    void nonLatinNames() {
        // Character.toUpperCase is a no-op for scripts without case, which is the
        // correct behaviour - the initial is still the first character.
        assertThat(Initials.of("अनन्या शर्मा")).isEqualTo("अश");
        assertThat(Initials.of("李 明")).isEqualTo("李明");
    }
}
