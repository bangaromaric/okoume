package ga.banga.okoume.core.memory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemorySizeTest {

    @ParameterizedTest
    @CsvSource({
            "512Mi, 536870912",
            "512MiB, 536870912",
            "240M, 240000000",
            "1Gi, 1073741824",
            "1G, 1000000000",
            "1048576, 1048576",
            "64Ki, 65536"
    })
    void parsesDecimalAndBinarySuffixes(String input, long expectedBytes) {
        assertThat(MemorySize.parse(input).bytes()).isEqualTo(expectedBytes);
    }

    @Test
    void parseIsCaseInsensitiveAndTrimsWhitespace() {
        assertThat(MemorySize.parse("  512mi ").bytes()).isEqualTo(536_870_912L);
    }

    @Test
    void rejectsGarbage() {
        assertThatThrownBy(() -> MemorySize.parse("not-a-size"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void formatsBinaryUnits() {
        assertThat(MemorySize.ofMebi(111).format()).isEqualTo("111Mi");
        assertThat(MemorySize.ofGibi(2).format()).isEqualTo("2.0Gi");
    }

    @Test
    void formatsNegativeHeap() {
        assertThat(MemorySize.ofBytes(-88_417_088L).format()).isEqualTo("-84Mi");
    }
}
