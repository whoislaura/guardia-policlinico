package cu.policlinico.modelo;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PacienteTest {
    private static Paciente paciente(String ci, String nombre, String telefono) {
        return new Paciente(ci, nombre, LocalDate.of(2000, 1, 1), "F", "Casa", telefono);
    }

    @Test
    void carneExigeExactamenteOnceDigitos() {
        for (String ci : new String[] {"1234567890", "123456789012", "12345A78901", "12345 78901"}) {
            assertThrows(IllegalArgumentException.class, () -> paciente(ci, "Ana", "5555"));
        }
        assertDoesNotThrow(() -> paciente("01234567890", "Ana", "5555"));
    }

    @Test
    void nombreAceptaLetrasConSeparadoresYRechazaNumerosYSimbolos() {
        for (String nombre : new String[] {"Ana 2", "Ana_Elena", "-Ana", "Ana-", "Ana!"}) {
            assertThrows(IllegalArgumentException.class, () -> paciente("01234567890", nombre, "5555").validarRegistro());
        }
        assertDoesNotThrow(() -> paciente("01234567890", "María del Pilar D'Angelo-Suárez", "5555").validarRegistro());
        assertDoesNotThrow(() -> paciente("01234567890", "A".repeat(100), "5555").validarRegistro());
        assertThrows(IllegalArgumentException.class,
                () -> paciente("01234567890", "A".repeat(101), "5555").validarRegistro());
    }

    @Test
    void telefonoAceptaPrefijoOpcionalPeroNoLetrasNiSeparadores() {
        for (String telefono : new String[] {"+", "12A3", "12 34", "12-34", "12+34", "++123", "1".repeat(21)}) {
            assertThrows(IllegalArgumentException.class,
                    () -> paciente("01234567890", "Ana", telefono).validarRegistro());
        }
        assertDoesNotThrow(() -> paciente("01234567890", "Ana", "1".repeat(20)).validarRegistro());
        assertDoesNotThrow(() -> paciente("01234567890", "Ana", "+" + "1".repeat(19)).validarRegistro());
    }

    @Test
    void fichaHistoricaPuedeLeersePeroDebeCorregirseAntesDeRegistrar() {
        Paciente historico = paciente("01234567890", "Paciente 1", "55-55");
        assertEquals("Paciente 1", historico.nombre());
        assertThrows(IllegalArgumentException.class, historico::validarRegistro);
    }
}
