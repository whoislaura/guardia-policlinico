package cu.policlinico.servicio;

import cu.policlinico.datos.LlegadaDAO;
import cu.policlinico.datos.ReporteGuardia;
import cu.policlinico.interfaz.ControladorGuardia;
import cu.policlinico.modelo.EstadoLlegada;
import cu.policlinico.modelo.Llegada;
import cu.policlinico.modelo.NivelTriaje;
import cu.policlinico.modelo.Paciente;

import java.sql.SQLException;
import java.time.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ControladorGuardiaTest {
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-23T15:00:00Z"), ZoneOffset.UTC);

    @Test
    void reclasificacionAtraviesaControladorServicioPersistenciaYCola() {
        PersistenciaPrueba dao = new PersistenciaPrueba();
        ServicioGuardia servicio = new ServicioGuardia(dao, new Sesion("enfermera", "ENFERMERA", null), RELOJ);
        ControladorGuardia controlador = new ControladorGuardia(servicio);
        assertFalse(controlador.reclasificar("00000000001", " rojo ", "Dificultad respiratoria").startsWith("Error:"));
        assertEquals(NivelTriaje.ROJO, dao.guarda.nivel());
        assertEquals(NivelTriaje.ROJO, servicio.consultarEspera()[0].nivel());
        assertTrue(controlador.consultarEspera().contains("ROJO"));
    }

    @Test
    void campoNivelInvalidoInformaEnEspanolSinLlegarADao() {
        PersistenciaPrueba dao = new PersistenciaPrueba();
        ControladorGuardia controlador = controlador(dao, "ENFERMERA");
        String mensaje = controlador.reclasificar("00000000001", "azul", "Empeora");
        assertEquals("Error: Seleccione ROJO, AMARILLO o VERDE.", mensaje);
        assertEquals(NivelTriaje.VERDE, dao.guarda.nivel());
    }

    @Test
    void erroresDeFechaYNumeroNoExponenExcepcionesTecnicas() {
        ControladorGuardia controlador = controlador(new PersistenciaPrueba(), "ENFERMERA");
        assertEquals("Error: Introduzca la fecha de nacimiento como AAAA-MM-DD.",
                controlador.registrarLlegada("00000000002", "Ana", "31/02/2020", "F", "Casa", "5555", "Fiebre", "VERDE", false));
        assertEquals("Error: La llegada y el diagnóstico deben ser números enteros válidos.",
                controlador.finalizarAtencion("texto", "1", "Tratamiento", "ALTA", null));
    }

    @Test
    void falloDeBdMuestraMensajeClaroYConservaLaEspera() {
        PersistenciaPrueba dao = new PersistenciaPrueba();
        ControladorGuardia controlador = controlador(dao, "ENFERMERA");
        dao.fallar = true;
        String mensaje = controlador.reclasificar("00000000001", "ROJO", "Empeora");
        assertTrue(mensaje.startsWith("Error: No se pudo guardar la reclasificación."));
        assertFalse(mensaje.contains("SQL interno"));
        assertTrue(controlador.consultarEspera().contains("VERDE"));
    }

    @Test
    void medicoRecibeMensajeDeColaVaciaYEnfermeraNoPuedeLlamar() {
        PersistenciaPrueba dao = new PersistenciaPrueba();
        assertEquals("No hay pacientes en espera.", controlador(dao, "MEDICO").llamarSiguiente());
        assertEquals("Error: No tiene permiso para realizar esta operación.",
                controlador(dao, "ENFERMERA").llamarSiguiente());
    }

    private ControladorGuardia controlador(PersistenciaPrueba dao, String rol) {
        return new ControladorGuardia(new ServicioGuardia(dao,
                new Sesion("prueba", rol, "MEDICO".equals(rol) ? "M1" : null), RELOJ));
    }

    private static final class PersistenciaPrueba implements LlegadaDAO {
        private Llegada guarda = new Llegada(1,
                new Paciente("00000000001", "Ana", LocalDate.of(2000, 1, 1), "F", "Casa", "5555"),
                LocalDateTime.of(2026, 11, 23, 8, 0), NivelTriaje.VERDE, false, EstadoLlegada.EN_ESPERA);
        private boolean fallar;

        @Override public Paciente buscarPaciente(String ci) { throw new AssertionError("Consulta inesperada"); }
        @Override public Llegada[] cargarAtencionesAbiertas(String medico) { throw new AssertionError("Consulta inesperada"); }
        @Override public String[] cargarDiagnosticos() { throw new AssertionError("Consulta inesperada"); }
        @Override public String[][] consultarReporte(ReporteGuardia reporte, LocalDateTime inicio) {
            throw new AssertionError("Consulta inesperada");
        }
        @Override public void finalizarAtencion(long n, String m, String d, String t, String dst, String p, LocalDateTime i) {
            throw new AssertionError("Cierre inesperado");
        }
        @Override public Llegada[] cargarEnEspera() { return new Llegada[] {guarda}; }
        @Override public void reclasificarPersistida(long n, NivelTriaje anterior, NivelTriaje nuevo,
                                                     String motivo, LocalDateTime instante) throws SQLException {
            if (fallar) throw new SQLException("SQL interno");
            guarda = guarda.conNivel(nuevo);
        }
        @Override public Llegada registrarLlegada(Paciente p, String m, NivelTriaje n, boolean e, LocalDateTime i) {
            throw new UnsupportedOperationException();
        }
        @Override public Llegada llamarSiguiente(String m, LocalDateTime i) { return null; }
        @Override public void finalizarAtencion(long n, String m, int d, String t, String dst, String p, LocalDateTime i) {
            throw new UnsupportedOperationException();
        }
    }
}
