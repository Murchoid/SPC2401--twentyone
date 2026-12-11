package ke.kyu.campusgrade.common;

import ke.kyu.campusgrade.common.exception.InvalidMarkException;
import ke.kyu.campusgrade.common.protocol.ValidationUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ValidationUtilsTest {

    @Test
    void acceptsBoundaryMarksZeroAndHundred() {
        assertDoesNotThrow(() -> ValidationUtils.validateMark(0));
        assertDoesNotThrow(() -> ValidationUtils.validateMark(100));
    }

    @Test
    void rejectsOutOfRangeMarks() {
        assertThrows(InvalidMarkException.class, () -> ValidationUtils.validateMark(-1));
        assertThrows(InvalidMarkException.class, () -> ValidationUtils.validateMark(101));
    }

    @Test
    void rejectsBlankIdentifiers() {
        assertThrows(InvalidMarkException.class, () -> ValidationUtils.requireNonBlank("  ", "studentId"));
        assertDoesNotThrow(() -> assertEquals("SPC2401", ValidationUtils.requireNonBlank(" SPC2401 ", "unitCode")));
    }
}
