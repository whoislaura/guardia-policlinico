package cu.policlinico.servicio;

import cu.policlinico.datos.LlegadaDAO;
import cu.policlinico.datos.LlegadaJdbcDAO;
import cu.policlinico.datos.ReporteGuardia;
import cu.policlinico.datos.UsuarioJdbcDAO;
import cu.policlinico.interfaz.ControladorGuardia;
import cu.policlinico.modelo.EstadoLlegada;
import cu.policlinico.modelo.Llegada;
import cu.policlinico.modelo.NivelTriaje;
import cu.policlinico.modelo.Paciente;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import java.io.IOException;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="PG_TEST_URL",matches=".+")
class PostgreSQLIntegracionTest {
    private static final LocalDateTime CARGA_FIJA = LocalDateTime.of(2026, 11, 23, 8, 20);

    @Test void scriptsRestriccionesYFlujoPersistente() throws Exception {
        PGSimpleDataSource ds=new PGSimpleDataSource();
        ds.setURL(System.getenv("PG_TEST_URL"));
        String schema="is2_"+Long.toUnsignedString(System.nanoTime());
        try(Connection c=ds.getConnection();Statement st=c.createStatement()){st.execute("CREATE SCHEMA "+schema);}
        ds.setCurrentSchema(schema);
        LlegadaJdbcDAO dao = new LlegadaJdbcDAO(ds);
        try {
            try(Connection c=ds.getConnection();Statement st=c.createStatement()) {
                st.execute(Files.readString(Path.of("db/01_creacion.sql")));
                try (ResultSet usuarios = st.executeQuery("SELECT count(*) FROM usuario")) {
                    assertTrue(usuarios.next());
                    assertEquals(0, usuarios.getInt(1), "El esquema por sí solo no crea usuarios");
                }
                assertTrue(dao.cargarMinutosEsperaDemo().isEmpty(), "El esquema normal no contiene datos demo");
                cargarDatosEjemplo(st, CARGA_FIJA);
                st.execute(Files.readString(Path.of("db/03_consultas.sql")));
                try (ResultSet disparadores = st.executeQuery("""
                        SELECT t.tgname FROM pg_trigger t
                        JOIN pg_class c ON c.oid = t.tgrelid
                        JOIN pg_namespace n ON n.oid = c.relnamespace
                        WHERE n.nspname = current_schema() AND NOT t.tgisinternal
                        """)) {
                    assertFalse(disparadores.next(), "El esquema solo usa los mecanismos internos de PostgreSQL");
                }
            }
            assertEquals(Map.of(1L, 20, 2L, 15, 3L, 10, 4L, 5), dao.cargarMinutosEsperaDemo());
            assertEquals(4,dao.cargarEnEspera().length);
            LocalDateTime ahora=LocalDateTime.of(2026,11,23,8,30);
            assertThrows(IllegalArgumentException.class, () -> dao.llamarSiguiente("M01", CARGA_FIJA.minusHours(1)));
            assertEquals(4, dao.cargarEnEspera().length);
            Llegada primera=dao.llamarSiguiente("M01",ahora);
            assertEquals("00000000002",primera.paciente().ci());
            assertEquals(EstadoLlegada.EN_ATENCION,primera.estado());
            Llegada nueva=dao.registrarLlegada(primera.paciente(),"Nueva consulta",NivelTriaje.VERDE,false,ahora.plusMinutes(1));
            assertFalse(dao.cargarMinutosEsperaDemo().containsKey(nueva.numero()), "La nueva llegada usa su hora real");
            assertThrows(SQLException.class,()->dao.registrarLlegada(primera.paciente(),"Duplicada",NivelTriaje.VERDE,false,ahora.plusMinutes(2)));
            assertThrows(IllegalArgumentException.class, () -> dao.reclasificarPersistida(
                    primera.numero(), NivelTriaje.ROJO, NivelTriaje.VERDE, "Baja inválida", ahora.plusMinutes(3)));
            dao.reclasificarPersistida(nueva.numero(),NivelTriaje.VERDE,NivelTriaje.ROJO,"Empeora",ahora.plusMinutes(3));
            assertThrows(IllegalStateException.class, () -> dao.llamarSiguiente("M01", ahora.plusMinutes(4)));
            assertArrayEquals(new Llegada[]{primera}, dao.cargarAtencionesAbiertas("M01"));
            assertThrows(IllegalArgumentException.class,()->dao.finalizarAtencion(primera.numero(),"M01",1,"Tratamiento","REMISION",null,ahora.plusMinutes(5)));
            try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                st.executeUpdate("UPDATE atencion SET hora_inicio = hora_inicio - interval '1 day' WHERE id_llegada = " + primera.numero());
                assertThrows(IllegalStateException.class, () -> dao.finalizarAtencion(
                        primera.numero(), "M01", 1, "Tratamiento", "ALTA", null, ahora.plusMinutes(5)));
                assertArrayEquals(new Llegada[]{primera}, dao.cargarAtencionesAbiertas("M01"));
                st.executeUpdate("UPDATE atencion SET hora_inicio = hora_inicio + interval '1 day' WHERE id_llegada = " + primera.numero());

                dao.finalizarAtencion(primera.numero(),"M01",1,"Tratamiento","ALTA",null,ahora.plusMinutes(5));
                try (ResultSet cerrada = st.executeQuery("SELECT l.estado, a.hora_fin FROM llegada l "
                        + "JOIN atencion a ON a.id_llegada = l.id_llegada WHERE l.id_llegada = " + primera.numero())) {
                    assertTrue(cerrada.next());
                    assertEquals("ATENDIDO", cerrada.getString("estado"));
                    assertEquals(ahora.plusMinutes(5), cerrada.getObject("hora_fin", LocalDateTime.class));
                }
            }
            assertEquals(nueva.numero(),dao.llamarSiguiente("M01",ahora.plusMinutes(6)).numero());
            ServicioAutenticacion acceso = new ServicioAutenticacion(new UsuarioJdbcDAO(ds));
            String claveDemo = "DemoGuardia2026";
            try (Sesion enfermeria = acceso.autenticar("demo_enfermeria", claveDemo.toCharArray());
                 Sesion medicina = acceso.autenticar("demo_medico", claveDemo.toCharArray());
                 Sesion direccion = acceso.autenticar("demo_direccion", claveDemo.toCharArray())) {
                assertEquals("ENFERMERA", enfermeria.rol());
                assertNull(enfermeria.codigoMedico());
                assertEquals("MEDICO", medicina.rol());
                assertEquals("M01", medicina.codigoMedico());
                assertEquals("DIRECTOR", direccion.rol());
                assertNull(direccion.codigoMedico());

                Clock reloj = Clock.fixed(ahora.plusMinutes(6).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
                ServicioGuardia servicio = new ServicioGuardia(dao, enfermeria, reloj);
                String resultado = new ControladorGuardia(servicio).reclasificar("00000000003", "ROJO", "Empeora");
                assertFalse(resultado.startsWith("Error"), resultado);
            }
            assertEquals(NivelTriaje.ROJO,java.util.Arrays.stream(dao.cargarEnEspera()).filter(l->l.paciente().ci().equals("00000000003")).findFirst().orElseThrow().nivel());
            Llegada verde=java.util.Arrays.stream(dao.cargarEnEspera()).filter(l->l.nivel()==NivelTriaje.VERDE).findFirst().orElseThrow();
            // Rechazar el historial de esta llegada después del UPDATE para comprobar la reversión.
            try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                st.execute("ALTER TABLE reclasificacion ADD CONSTRAINT fallo_historial CHECK (id_llegada <> " + verde.numero() + ")");
            }
            SQLException falloHistorial = assertThrows(SQLException.class, () -> dao.reclasificarPersistida(
                    verde.numero(), NivelTriaje.VERDE, NivelTriaje.ROJO, "Empeora", ahora.plusMinutes(6)));
            assertEquals("23514", falloHistorial.getSQLState());
            Llegada persistida=java.util.Arrays.stream(dao.cargarEnEspera()).filter(l->l.numero()==verde.numero()).findFirst().orElseThrow();
            assertEquals(NivelTriaje.VERDE,persistida.nivel());
        } finally {
            try(Connection c=ds.getConnection();Statement st=c.createStatement()){st.execute("DROP SCHEMA "+schema+" CASCADE");}
        }
    }

    @Test
    void dosMedicosSoloPuedenAsignarUnaVezLaUnicaLlegada() throws Exception {
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setURL(System.getenv("PG_TEST_URL"));
        ds.setConnectTimeout(5);
        ds.setSocketTimeout(8);
        String schema = "llamados_" + Long.toUnsignedString(System.nanoTime());
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE SCHEMA " + schema);
        }
        ds.setCurrentSchema(schema);
        try {
            try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                st.execute(Files.readString(Path.of("db/01_creacion.sql")));
                st.execute("""
                        INSERT INTO medico VALUES
                            ('M01', 'Médico uno', 'Medicina general', 'RP001'),
                            ('M02', 'Médico dos', 'Medicina general', 'RP002')
                        """);
            }
            LlegadaDAO dao = new LlegadaJdbcDAO(ds);
            LocalDateTime llegada = LocalDateTime.of(2026, 11, 23, 8, 0);
            Paciente paciente = new Paciente("00000000101", "Paciente de prueba",
                    LocalDate.of(1985, 1, 1), "F", "Casa", "555");
            Llegada registrada = dao.registrarLlegada(paciente, "Consulta", NivelTriaje.AMARILLO, false, llegada);
            LocalDateTime llamado = llegada.plusMinutes(5);

            CyclicBarrier inicio = new CyclicBarrier(2);
            ExecutorService ejecutor = Executors.newFixedThreadPool(2);
            try {
                Future<Llegada> primera = ejecutor.submit(() -> {
                    inicio.await(5, SECONDS);
                    return new LlegadaJdbcDAO(ds).llamarSiguiente("M01", llamado);
                });
                Future<Llegada> segunda = ejecutor.submit(() -> {
                    inicio.await(5, SECONDS);
                    return new LlegadaJdbcDAO(ds).llamarSiguiente("M02", llamado);
                });
                Llegada resultadoUno = primera.get(12, SECONDS);
                Llegada resultadoDos = segunda.get(12, SECONDS);
                assertTrue((resultadoUno == null) != (resultadoDos == null),
                        "Solo uno de los médicos debe recibir una llegada");
                Llegada asignada = resultadoUno == null ? resultadoDos : resultadoUno;
                String medico = resultadoUno == null ? "M02" : "M01";
                assertEquals(registrada.numero(), asignada.numero());
                assertEquals(EstadoLlegada.EN_ATENCION, asignada.estado());
                assertEquals(0, dao.cargarEnEspera().length);

                try (Connection c = ds.getConnection(); Statement st = c.createStatement();
                     ResultSet rs = st.executeQuery("SELECT id_llegada, codigo_medico FROM atencion")) {
                    assertTrue(rs.next(), "Debe existir una atención persistida");
                    assertEquals(registrada.numero(), rs.getLong("id_llegada"));
                    assertEquals(medico, rs.getString("codigo_medico"));
                    assertFalse(rs.next(), "La misma llegada no debe tener una segunda atención");
                }
            } finally {
                ejecutor.shutdownNow();
                ejecutor.awaitTermination(12, SECONDS);
            }
        } finally {
            ds.setCurrentSchema("public");
            try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                st.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }

    @Test
    void cargaDemoRespetaElCambioDeGuardiaALasSiete() throws Exception {
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setURL(System.getenv("PG_TEST_URL"));
        String schema = "demo_" + Long.toUnsignedString(System.nanoTime());
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE SCHEMA " + schema);
        }
        ds.setCurrentSchema(schema);
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            LocalDateTime referencia = LocalDateTime.of(2026, 11, 24, 7, 15);
            LocalDateTime guardiaActual = referencia.toLocalDate().atTime(7, 0);
            LocalDateTime guardiaAnterior = guardiaActual.minusDays(1);
            st.execute(Files.readString(Path.of("db/01_creacion.sql")));
            cargarDatosEjemplo(st, referencia);

            try (ResultSet llegadas = st.executeQuery("""
                    SELECT id_llegada, fecha_hora_llegada, inicio_guardia
                    FROM llegada ORDER BY id_llegada
                    """)) {
                int[] minutos = {20, 15, 10, 5, 75, 65};
                for (int i = 0; i < minutos.length; i++) {
                    assertTrue(llegadas.next());
                    assertEquals(i + 1, llegadas.getInt("id_llegada"));
                    assertEquals(referencia.minusMinutes(minutos[i]),
                            llegadas.getObject("fecha_hora_llegada", LocalDateTime.class));
                    LocalDateTime guardia = i == 0 || i >= 4 ? guardiaAnterior : guardiaActual;
                    assertEquals(guardia, llegadas.getObject("inicio_guardia", LocalDateTime.class));
                }
                assertFalse(llegadas.next());
            }

            // Q01 prefiere la guardia anterior, que contiene las dos atenciones finalizadas.
            assertTrue(st.execute(Files.readString(Path.of("db/03_consultas.sql"))));
            try (ResultSet niveles = st.getResultSet()) {
                for (int esperadas : new int[]{0, 1, 2}) {
                    assertTrue(niveles.next());
                    assertEquals(esperadas, niveles.getInt("llegadas"));
                }
                assertFalse(niveles.next());
            }
        } finally {
            ds.setCurrentSchema("public");
            try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                st.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }

    @Test void operacionesGraficasPersistenYRespetanElRol() throws Exception {
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setURL(System.getenv("PG_TEST_URL"));
        String schema = "fx_" + Long.toUnsignedString(System.nanoTime());
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE SCHEMA " + schema);
        }
        ds.setCurrentSchema(schema);
        try {
            try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                st.execute(Files.readString(Path.of("db/01_creacion.sql")));
                cargarDatosEjemplo(st, CARGA_FIJA);
                st.execute("INSERT INTO medico VALUES ('M02','Otro médico','Medicina general','RP002')");
            }
            LlegadaDAO dao = new LlegadaJdbcDAO(ds);
            LocalDate dia = LocalDate.of(2026, 11, 23);
            Clock reloj = Clock.fixed(dia.atTime(9, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
            ServicioGuardia enfermeria = new ServicioGuardia(dao, new Sesion("triaje", "ENFERMERA", null), reloj);
            ServicioGuardia medico = new ServicioGuardia(dao, new Sesion("medico", "MEDICO", "M01"), reloj);
            ServicioGuardia otroMedico = new ServicioGuardia(dao, new Sesion("otro", "MEDICO", "M02"), reloj);
            ServicioGuardia direccion = new ServicioGuardia(dao, new Sesion("director", "DIRECTOR", null), reloj);
            assertNotNull(enfermeria.buscarPaciente("00000000005"), "Puede precargar una ficha ya atendida");
            assertNull(enfermeria.buscarPaciente("00000001000"));
            assertThrows(SecurityException.class, () -> direccion.buscarPaciente("00000000005"));
            assertThrows(SecurityException.class, () -> enfermeria.consultarReporte(ReporteGuardia.NIVEL, dia));
            assertThrows(SecurityException.class, direccion::consultarAtencionesAbiertas);

            Llegada primera = medico.llamarSiguiente();
            Llegada segunda = otroMedico.llamarSiguiente();
            assertArrayEquals(new Llegada[]{primera}, medico.consultarAtencionesAbiertas());
            assertArrayEquals(new Llegada[]{segunda}, otroMedico.consultarAtencionesAbiertas());
            assertThrows(IllegalStateException.class, medico::llamarSiguiente);
            assertThrows(IllegalStateException.class, () ->
                    otroMedico.finalizarAtencion(primera.numero(), "Diagnóstico que debe revertirse", "Tratamiento", "ALTA", null));
            assertFalse(java.util.Arrays.asList(medico.consultarDiagnosticos()).contains("Diagnóstico que debe revertirse"));
            medico.finalizarAtencion(primera.numero(), "Cefalea de prueba", "Tratamiento", "ALTA", null);
            otroMedico.finalizarAtencion(segunda.numero(), "Cefalea de prueba", "Tratamiento", "ALTA", null);
            assertEquals(1, java.util.Arrays.stream(medico.consultarDiagnosticos()).filter("Cefalea de prueba"::equals).count());
            assertEquals(0, medico.consultarAtencionesAbiertas().length);

            for (ReporteGuardia reporte : ReporteGuardia.values()) {
                String[][] filas = direccion.consultarReporte(reporte, dia);
                assertTrue(filas.length > 0, reporte.toString());
                for (String[] fila : filas) assertEquals(reporte.columnas().length, fila.length);
            }
            assertTrue(java.util.Arrays.stream(direccion.consultarReporte(ReporteGuardia.DIAGNOSTICO, dia))
                    .anyMatch(fila -> fila[0].equals("Cefalea de prueba") && fila[1].equals("2")));
            assertEquals(0, direccion.consultarReporte(ReporteGuardia.DIAGNOSTICO, dia.plusDays(1)).length);
            for (String[] fila : direccion.consultarReporte(ReporteGuardia.NIVEL, dia.plusDays(1))) {
                assertEquals("0", fila[1]);
            }
            LocalDate corte = dia.plusDays(3);
            Paciente antes = new Paciente("00000000021", "Antes del corte", dia.minusYears(35), "F", "Casa", "555");
            Paciente despues = new Paciente("00000000022", "Justo en el corte", dia.minusYears(35), "F", "Casa", "555");
            dao.registrarLlegada(antes, "Prueba", NivelTriaje.VERDE, false, corte.atTime(6, 59, 59));
            dao.registrarLlegada(despues, "Prueba", NivelTriaje.AMARILLO, false, corte.atTime(7, 0));
            assertArrayEquals(new String[]{"Verde", "1"}, direccion.consultarReporte(ReporteGuardia.NIVEL, corte.minusDays(1))[2]);
            assertArrayEquals(new String[]{"Amarillo", "1"}, direccion.consultarReporte(ReporteGuardia.NIVEL, corte)[1]);
        } finally {
            ds.setCurrentSchema("public");
            try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
                st.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }

    private static void cargarDatosEjemplo(Statement st, LocalDateTime referencia) throws SQLException, IOException {
        st.execute("SET policlinico.demo_referencia = '" + referencia + "'");
        st.execute(Files.readString(Path.of("db/02_datos_ejemplo.sql")));
    }
}
