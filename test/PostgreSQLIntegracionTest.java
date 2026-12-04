import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="PG_TEST_URL",matches=".+")
class PostgreSQLIntegracionTest {
    @Test void scriptsRestriccionesYFlujoPersistente() throws Exception {
        PGSimpleDataSource ds=new PGSimpleDataSource();
        ds.setURL(System.getenv("PG_TEST_URL"));
        String schema="is2_"+Long.toUnsignedString(System.nanoTime());
        try(Connection c=ds.getConnection();Statement st=c.createStatement()){st.execute("CREATE SCHEMA "+schema);}
        ds.setCurrentSchema(schema);
        try {
            try(Connection c=ds.getConnection();Statement st=c.createStatement()) {
                st.execute(Files.readString(Path.of("output/is2/01_creacion.sql")));
                st.execute(Files.readString(Path.of("output/is2/02_datos_ejemplo.sql")));
                st.execute(Files.readString(Path.of("output/is2/03_consultas.sql")));
                assertThrows(SQLException.class,()->st.execute("UPDATE llegada SET nivel_triaje='VERDE' WHERE nivel_triaje='ROJO'"));
            }
            LlegadaJdbcDAO dao=new LlegadaJdbcDAO(ds);
            assertEquals(4,dao.cargarEnEspera().length);
            LocalDateTime ahora=LocalDateTime.of(2026,11,23,8,30);
            Llegada primera=dao.llamarSiguiente("M01",ahora);
            assertEquals("00000000002",primera.paciente().ci());
            assertEquals(EstadoLlegada.EN_ATENCION,primera.estado());
            Llegada nueva=dao.registrarLlegada(primera.paciente(),"Nueva consulta",NivelTriaje.VERDE,false,ahora.plusMinutes(1));
            assertThrows(SQLException.class,()->dao.registrarLlegada(primera.paciente(),"Duplicada",NivelTriaje.VERDE,false,ahora.plusMinutes(2)));
            dao.reclasificarPersistida(nueva.numero(),NivelTriaje.VERDE,NivelTriaje.ROJO,"Empeora",ahora.plusMinutes(3));
            assertEquals(nueva.numero(),dao.llamarSiguiente("M01",ahora.plusMinutes(4)).numero());
            assertThrows(IllegalArgumentException.class,()->dao.finalizarAtencion(primera.numero(),"M01",1,"Tratamiento","REMISION",null,ahora.plusMinutes(5)));
            dao.finalizarAtencion(primera.numero(),"M01",1,"Tratamiento","ALTA",null,ahora.plusMinutes(5));
            String hash=ServicioAutenticacion.generarHash("ClavePrueba".toCharArray());
            try(Connection c=ds.getConnection();PreparedStatement st=c.prepareStatement(
                    "INSERT INTO usuario(nombre_usuario,hash_contrasena,rol,activo) VALUES ('enfermera',?,'ENFERMERA',true)")) {
                st.setString(1,hash);st.executeUpdate();
            }
            var sesion=new ServicioAutenticacion(new UsuarioJdbcDAO(ds)).autenticar("enfermera","ClavePrueba".toCharArray());
            var servicio=new ServicioGuardia(dao,sesion,Clock.fixed(ahora.plusMinutes(6).toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
            String resultado=new ControladorGuardia(servicio).reclasificar("00000000003","ROJO","Empeora");
            assertFalse(resultado.startsWith("Error"),resultado);
            assertEquals(NivelTriaje.ROJO,java.util.Arrays.stream(dao.cargarEnEspera()).filter(l->l.paciente().ci().equals("00000000003")).findFirst().orElseThrow().nivel());
            // Forzar fallo del historial después del UPDATE para comprobar atomicidad.
            try(Connection c=ds.getConnection();Statement st=c.createStatement()) {
                st.execute("CREATE FUNCTION fallo_historial() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'Fallo de prueba'; END $$");
                st.execute("CREATE TRIGGER fallo_historial BEFORE INSERT ON reclasificacion FOR EACH ROW EXECUTE FUNCTION fallo_historial()");
            }
            Llegada verde=java.util.Arrays.stream(dao.cargarEnEspera()).filter(l->l.nivel()==NivelTriaje.VERDE).findFirst().orElseThrow();
            assertThrows(SQLException.class,()->dao.reclasificarPersistida(verde.numero(),NivelTriaje.VERDE,NivelTriaje.ROJO,"Empeora",ahora.plusMinutes(6)));
            Llegada persistida=java.util.Arrays.stream(dao.cargarEnEspera()).filter(l->l.numero()==verde.numero()).findFirst().orElseThrow();
            assertEquals(NivelTriaje.VERDE,persistida.nivel());
        } finally {
            try(Connection c=ds.getConnection();Statement st=c.createStatement()){st.execute("DROP SCHEMA "+schema+" CASCADE");}
        }
    }
}
