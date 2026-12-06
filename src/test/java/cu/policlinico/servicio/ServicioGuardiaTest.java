package cu.policlinico.servicio;

import cu.policlinico.datos.LlegadaDAO;
import cu.policlinico.datos.ReporteGuardia;
import cu.policlinico.modelo.EstadoLlegada;
import cu.policlinico.modelo.Llegada;
import cu.policlinico.modelo.NivelTriaje;
import cu.policlinico.modelo.Paciente;

import org.junit.jupiter.api.Test;
import java.sql.SQLException;
import java.time.*;

import static org.junit.jupiter.api.Assertions.*;

class ServicioGuardiaTest {
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-23T15:00:00Z"),
            ZoneId.of("America/Havana"));
    private static final LocalDateTime AHORA = LocalDateTime.now(RELOJ);

    private static Paciente paciente(long id) {
        return new Paciente(String.format("%011d", id), "Paciente", LocalDate.of(2000, 1, 1),
                "F", "Dirección", "55555555");
    }

    private static Llegada llegada(long id, NivelTriaje nivel) {
        return new Llegada(id, paciente(id), AHORA.minusHours(1), nivel, false, EstadoLlegada.EN_ESPERA);
    }

    private ServicioGuardia servicio(DAOPrueba dao, String rol) {
        return new ServicioGuardia(dao, new Sesion("prueba", rol, "MEDICO".equals(rol) ? "M1" : null), RELOJ);
    }

    @Test
    void cargaAlIniciarOrdenaYNoExponeElArregloInterno() {
        DAOPrueba dao = new DAOPrueba(llegada(1, NivelTriaje.VERDE), llegada(2, NivelTriaje.ROJO));
        ServicioGuardia servicio = servicio(dao, "ENFERMERA");
        Llegada[] vista = servicio.consultarEspera();
        assertEquals(2, vista[0].numero());
        vista[0] = null;
        assertNotNull(servicio.consultarEspera()[0]);
        assertTrue(servicio.estaSincronizada());
    }

    @Test
    void cp02ReclasificarVaciaNoTocaPersistencia() {
        DAOPrueba dao = new DAOPrueba();
        ServicioGuardia servicio = servicio(dao, "ENFERMERA");
        assertThrows(IllegalArgumentException.class,
                () -> servicio.reclasificar("00000000001", NivelTriaje.ROJO, "Empeora"));
        assertEquals(0, dao.mutaciones);
        assertEquals(0, servicio.consultarEspera().length);
    }

    @Test
    void cp03ReclasificaUnElementoPersistiendoAntesDeActualizarLaCola() {
        Llegada original = llegada(1, NivelTriaje.VERDE);
        DAOPrueba dao = new DAOPrueba(original);
        ServicioGuardia servicio = servicio(dao, "ENFERMERA");
        servicio.reclasificar(original.paciente().ci(), NivelTriaje.ROJO, "  Empeora  ");
        assertEquals(1, dao.mutaciones);
        assertEquals("Empeora", dao.motivo);
        assertEquals(AHORA, dao.instante);
        assertEquals(NivelTriaje.VERDE, dao.anterior);
        Llegada vista = servicio.consultarEspera()[0];
        assertEquals(NivelTriaje.ROJO, vista.nivel());
        assertEquals(original.fechaHora(), vista.fechaHora());
        assertEquals(original.numero(), vista.numero());
    }

    @Test
    void cp06Y09ValidacionesNoInvocanDao() {
        DAOPrueba dao = new DAOPrueba(llegada(1, NivelTriaje.AMARILLO));
        ServicioGuardia servicio = servicio(dao, "ENFERMERA");
        assertThrows(IllegalArgumentException.class,
                () -> servicio.reclasificar("00000000001", NivelTriaje.VERDE, "Empeora"));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.reclasificar("", NivelTriaje.ROJO, "Empeora"));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.reclasificar("00000000001", NivelTriaje.ROJO, " "));
        assertEquals(0, dao.mutaciones);
        assertEquals(NivelTriaje.AMARILLO, servicio.consultarEspera()[0].nivel());
    }

    @Test
    void cp10RolYCierreDeSesionImpidenOperaciones() {
        DAOPrueba dao = new DAOPrueba(llegada(1, NivelTriaje.VERDE));
        dao.fallarCarga = true;
        Sesion sesion = new Sesion("directora", "DIRECTOR", null);
        ServicioGuardia servicio = new ServicioGuardia(dao, sesion, RELOJ);
        assertThrows(SecurityException.class,
                () -> servicio.reclasificar("00000000001", NivelTriaje.ROJO, "Empeora"));
        assertThrows(SecurityException.class, servicio::consultarEspera);
        assertThrows(SecurityException.class, () -> servicio.buscarPaciente("00000000001"));
        sesion.close();
        assertThrows(SecurityException.class, servicio::reconstruirEspera);
        assertEquals(0, dao.mutaciones);
    }

    @Test
    void cp11FalloDePersistenciaConservaElNivelPrevio() {
        DAOPrueba dao = new DAOPrueba(llegada(1, NivelTriaje.VERDE));
        ServicioGuardia servicio = servicio(dao, "ENFERMERA");
        dao.fallarCambio = true;
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> servicio.reclasificar("00000000001", NivelTriaje.ROJO, "Empeora"));
        assertInstanceOf(SQLException.class, error.getCause());
        assertEquals(NivelTriaje.VERDE, servicio.consultarEspera()[0].nivel());
        assertTrue(servicio.estaSincronizada());
    }

    @Test
    void cp12ConflictoRecuperaEstadoPersistidoDeOtroPuesto() {
        DAOPrueba dao = new DAOPrueba(llegada(1, NivelTriaje.VERDE));
        ServicioGuardia servicio = servicio(dao, "ENFERMERA");
        dao.datos = new Llegada[] {llegada(1, NivelTriaje.AMARILLO)};
        dao.fallarCambio = true;
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> servicio.reclasificar("00000000001", NivelTriaje.ROJO, "Empeora"));
        assertTrue(error.getMessage().contains("La llegada cambió"));
        assertEquals(NivelTriaje.AMARILLO, servicio.consultarEspera()[0].nivel());
    }

    @Test
    void cp13RecargaFallidaTrasCommitInformaQueSeGuardoYBloqueaReintentos() {
        DAOPrueba dao = new DAOPrueba(llegada(1, NivelTriaje.VERDE));
        ServicioGuardia servicio = servicio(dao, "ENFERMERA");
        dao.fallarCargaTrasCambio = true;
        OperacionConfirmadaException error = assertThrows(OperacionConfirmadaException.class,
                () -> servicio.reclasificar("00000000001", NivelTriaje.ROJO, "Empeora"));
        assertTrue(error.getMessage().contains("se guardó"));
        assertFalse(servicio.estaSincronizada());
        assertThrows(IllegalStateException.class,
                () -> servicio.reclasificar("00000000001", NivelTriaje.ROJO, "Empeora"));
        assertEquals(1, dao.mutaciones);
        dao.fallarCarga = false;
        servicio.reconstruirEspera();
        assertEquals(NivelTriaje.ROJO, servicio.consultarEspera()[0].nivel());
    }

    @Test
    void registraConNumeroGeneradoPorDaoYRelojInyectado() {
        DAOPrueba dao = new DAOPrueba();
        ServicioGuardia servicio = servicio(dao, "ENFERMERA");
        Llegada resultado = servicio.registrarLlegada(paciente(1), "  Fiebre  ", NivelTriaje.AMARILLO, false);
        assertEquals(100, resultado.numero());
        assertEquals(AHORA, resultado.fechaHora());
        assertEquals("Fiebre", dao.motivo);
        assertEquals(1, servicio.consultarEspera().length);
    }

    @Test
    void registroInvalidoNoLlegaAlDao() {
        DAOPrueba dao = new DAOPrueba();
        ServicioGuardia servicio = servicio(dao, "ENFERMERA");
        Paciente conNumero = new Paciente("00000000001", "Ana 2", LocalDate.of(2000, 1, 1),
                "F", "Casa", "5555");
        Paciente telefonoInvalido = new Paciente("00000000001", "Ana", LocalDate.of(2000, 1, 1),
                "F", "Casa", "55A5");
        Paciente sexoInvalido = new Paciente("00000000001", "Ana", LocalDate.of(2000, 1, 1),
                "Z", "Casa", "5555");
        Paciente nacimientoFuturo = new Paciente("00000000001", "Ana", AHORA.toLocalDate().plusDays(1),
                "F", "Casa", "5555");
        for (Paciente paciente : new Paciente[] {conNumero, telefonoInvalido, sexoInvalido, nacimientoFuturo}) {
            assertThrows(IllegalArgumentException.class,
                    () -> servicio.registrarLlegada(paciente, "Consulta", NivelTriaje.VERDE, false));
        }
        assertEquals(0, dao.mutaciones);
        assertEquals(0, servicio.consultarEspera().length);
    }

    @Test
    void duplicadoDeEsperaInformaLaReglaSinExponerSql() {
        DAOPrueba dao = new DAOPrueba(llegada(1, NivelTriaje.VERDE));
        ServicioGuardia servicio = servicio(dao, "ENFERMERA");
        dao.fallarCambio = true;
        dao.sqlState = "23505";
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> servicio.registrarLlegada(paciente(1), "Nueva consulta", NivelTriaje.VERDE, false));
        assertTrue(error.getMessage().contains("ya tiene una llegada en espera"));
        assertEquals(1, servicio.consultarEspera().length);
    }

    @Test
    void llamadaLaDecideDaoYNoUnaCopiaLocalObsoleta() {
        DAOPrueba dao = new DAOPrueba(llegada(1, NivelTriaje.VERDE));
        ServicioGuardia servicio = servicio(dao, "MEDICO");
        dao.datos = new Llegada[] {llegada(2, NivelTriaje.ROJO), llegada(1, NivelTriaje.VERDE)};
        Llegada llamada = servicio.llamarSiguiente();
        assertEquals(2, llamada.numero());
        assertEquals(EstadoLlegada.EN_ATENCION, llamada.estado());
        assertEquals("M1", dao.medico);
        assertEquals(1, servicio.consultarEspera()[0].numero());
    }

    @Test
    void llamarConColaVaciaDevuelveNull() {
        DAOPrueba dao = new DAOPrueba();
        ServicioGuardia servicio = servicio(dao, "MEDICO");
        assertNull(servicio.llamarSiguiente());
        assertEquals(0, servicio.consultarEspera().length);
    }

    @Test
    void cierreValidaRemisionYEnvíaMedicoDeLaSesion() {
        DAOPrueba dao = new DAOPrueba();
        ServicioGuardia servicio = servicio(dao, "MEDICO");
        assertThrows(IllegalArgumentException.class,
                () -> servicio.finalizarAtencion(1, 1, "Tratamiento", "REMISION", " "));
        assertEquals(0, dao.mutaciones);
        servicio.finalizarAtencion(1, 2, "Tratamiento", "REMISION", "Diagnóstico presuntivo");
        assertEquals(1, dao.mutaciones);
        assertEquals("M1", dao.medico);
        assertEquals(AHORA, dao.instante);
        assertEquals("REMISION", dao.destino);
    }

    private static final class DAOPrueba implements LlegadaDAO {
        private Llegada[] datos;
        private int mutaciones;
        private boolean fallarCambio;
        private boolean fallarCarga;
        private boolean fallarCargaTrasCambio;
        private String sqlState = "40001";
        private String motivo;
        private String medico;
        private String destino;
        private NivelTriaje anterior;
        private LocalDateTime instante;

        DAOPrueba(Llegada... datos) { this.datos = datos; }

        @Override public Paciente buscarPaciente(String ci) { throw new AssertionError("Consulta inesperada"); }
        @Override public Llegada[] cargarAtencionesAbiertas(String medico) { throw new AssertionError("Consulta inesperada"); }
        @Override public String[] cargarDiagnosticos() { throw new AssertionError("Consulta inesperada"); }
        @Override public String[][] consultarReporte(ReporteGuardia reporte, LocalDateTime inicio) {
            throw new AssertionError("Consulta inesperada");
        }
        @Override public void finalizarAtencion(long n, String m, String d, String t, String dst, String p, LocalDateTime i) {
            throw new AssertionError("Cierre inesperado");
        }

        @Override
        public Llegada[] cargarEnEspera() throws SQLException {
            if (fallarCarga) throw new SQLException("Fallo de conexión de prueba");
            return datos.clone();
        }

        private void cambio() throws SQLException {
            if (fallarCambio) throw new SQLException("Fallo o conflicto de prueba", sqlState);
            mutaciones++;
            if (fallarCargaTrasCambio) fallarCarga = true;
        }

        @Override
        public void reclasificarPersistida(long numero, NivelTriaje anterior, NivelTriaje nuevo,
                                           String motivo, LocalDateTime instante) throws SQLException {
            cambio();
            this.anterior = anterior;
            this.motivo = motivo;
            this.instante = instante;
            for (int i = 0; i < datos.length; i++) {
                if (datos[i].numero() == numero) datos[i] = datos[i].conNivel(nuevo);
            }
        }

        @Override
        public Llegada registrarLlegada(Paciente paciente, String motivo, NivelTriaje nivel,
                                        boolean embarazada, LocalDateTime instante) throws SQLException {
            cambio();
            this.motivo = motivo;
            Llegada llegada = new Llegada(100, paciente, instante, nivel, embarazada, EstadoLlegada.EN_ESPERA);
            Llegada[] nuevas = new Llegada[datos.length + 1];
            System.arraycopy(datos, 0, nuevas, 0, datos.length);
            nuevas[datos.length] = llegada;
            datos = nuevas;
            return llegada;
        }

        @Override
        public Llegada llamarSiguiente(String medico, LocalDateTime instante) throws SQLException {
            this.medico = medico;
            if (datos.length == 0) return null;
            cambio();
            Llegada primera = datos[0];
            Llegada[] restantes = new Llegada[datos.length - 1];
            System.arraycopy(datos, 1, restantes, 0, restantes.length);
            datos = restantes;
            return new Llegada(primera.numero(), primera.paciente(), primera.fechaHora(), primera.nivel(),
                    primera.embarazada(), EstadoLlegada.EN_ATENCION);
        }

        @Override
        public void finalizarAtencion(long numero, String medico, int diagnostico, String tratamiento,
                                       String destino, String presuntivo, LocalDateTime instante) throws SQLException {
            cambio();
            this.medico = medico;
            this.destino = destino;
            this.instante = instante;
        }
    }
}
