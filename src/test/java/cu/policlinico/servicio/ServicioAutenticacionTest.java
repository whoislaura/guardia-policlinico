package cu.policlinico.servicio;

import cu.policlinico.datos.UsuarioCuenta;

import org.junit.jupiter.api.Test;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class ServicioAutenticacionTest {
    @Test
    void credencialesRealesCreanSesionConRolYSeBorraLaClaveRecibida() {
        char[] claveInicial = "Clave de prueba".toCharArray();
        String hash = ServicioAutenticacion.generarHash(claveInicial);
        assertEquals('\0', claveInicial[0]);
        ServicioAutenticacion servicio = new ServicioAutenticacion(nombre ->
                new UsuarioCuenta(1, nombre, hash, "MEDICO", "M1"));
        char[] clave = "Clave de prueba".toCharArray();
        Sesion sesion = servicio.autenticar(" doctora ", clave);
        assertEquals("doctora", sesion.nombre());
        assertEquals("MEDICO", sesion.rol());
        assertEquals("M1", sesion.codigoMedico());
        assertEquals('\0', clave[0]);
        sesion.close();
        assertThrows(SecurityException.class, sesion::exigirActiva);
    }

    @Test
    void claveIncorrectaYUsuarioAusenteDanMismoMensaje() {
        String hash = ServicioAutenticacion.generarHash("Correcta".toCharArray());
        ServicioAutenticacion existente = new ServicioAutenticacion(nombre ->
                new UsuarioCuenta(1, nombre, hash, "ENFERMERA", null));
        ServicioAutenticacion ausente = new ServicioAutenticacion(nombre -> null);
        SecurityException clave = assertThrows(SecurityException.class,
                () -> existente.autenticar("enfermera", "Errónea".toCharArray()));
        SecurityException usuario = assertThrows(SecurityException.class,
                () -> ausente.autenticar("ausente", "Errónea".toCharArray()));
        assertEquals(clave.getMessage(), usuario.getMessage());
    }

    @Test
    void hashInvalidoNoIniciaSesion() {
        ServicioAutenticacion servicio = new ServicioAutenticacion(nombre ->
                new UsuarioCuenta(1, nombre, "pbkdf2$210000$no-base64$invalido", "ENFERMERA", null));
        assertThrows(SecurityException.class,
                () -> servicio.autenticar("enfermera", "Clave".toCharArray()));
    }

    @Test
    void falloDeBdNoCreaSesionYNoExponeSqlEnElMensaje() {
        ServicioAutenticacion servicio = new ServicioAutenticacion(nombre -> {
            throw new SQLException("SQL interno no destinado al usuario");
        });
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> servicio.autenticar("enfermera", "Clave".toCharArray()));
        assertTrue(error.getMessage().contains("conexión"));
        assertFalse(error.getMessage().contains("SQL interno"));
    }

    @Test
    void dosHashesDeLaMismaClaveUsanSalesDiferentes() {
        String primero = ServicioAutenticacion.generarHash("Clave".toCharArray());
        String segundo = ServicioAutenticacion.generarHash("Clave".toCharArray());
        assertNotEquals(primero, segundo);
        assertTrue(primero.startsWith("pbkdf2$210000$"));
    }

    @Test
    void usuarioDemasiadoLargoSeRechazaAntesDeConsultarLaBase() {
        ServicioAutenticacion servicio = new ServicioAutenticacion(nombre -> {
            throw new AssertionError("No debe consultar la base");
        });
        char[] clave = "Clave".toCharArray();
        assertThrows(IllegalArgumentException.class,
                () -> servicio.autenticar("u".repeat(61), clave));
        assertEquals('\0', clave[0]);
    }
}
