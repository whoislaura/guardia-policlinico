package cu.policlinico.datos;

import cu.policlinico.modelo.EstadoLlegada;
import cu.policlinico.modelo.Llegada;
import cu.policlinico.modelo.NivelTriaje;
import cu.policlinico.modelo.Paciente;

import javax.sql.DataSource;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

public final class LlegadaJdbcDAO implements LlegadaDAO {
    private static final String DATOS_LLEGADA = """
        SELECT l.id_llegada,l.fecha_hora_llegada,l.nivel_triaje,l.embarazada,l.estado,
               p.ci,p.nombre,p.fecha_nacimiento,p.sexo,p.direccion,p.telefono
        FROM llegada l JOIN paciente p ON p.ci=l.ci
        """;
    private final DataSource dataSource;

    public LlegadaJdbcDAO(DataSource dataSource) {
        if (dataSource == null) throw new IllegalArgumentException("Configure la conexión a la base de datos.");
        this.dataSource = dataSource;
    }

    @Override
    public Paciente buscarPaciente(String ci) throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement st = c.prepareStatement("""
                 SELECT ci,nombre,fecha_nacimiento,sexo,direccion,telefono FROM paciente WHERE ci=?
                 """)) {
            st.setString(1, ci);
            try (ResultSet rs = st.executeQuery()) {
                return rs.next() ? leerPaciente(rs) : null;
            }
        }
    }

    @Override
    public Llegada registrarLlegada(Paciente paciente, String motivo, NivelTriaje nivel, boolean embarazada, LocalDateTime instante) throws SQLException {
        if (paciente == null || nivel == null || instante == null || motivo == null || motivo.isBlank())
            throw new IllegalArgumentException("Complete los datos de la llegada.");
        paciente.edadEn(instante.toLocalDate());
        LocalDateTime inicio = instante.toLocalDate().atTime(7, 0);
        if (instante.isBefore(inicio)) inicio = inicio.minusDays(1);
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            try {
                bloquearCola(c);
                try (PreparedStatement st = c.prepareStatement("INSERT INTO guardia(inicio,fin) VALUES (?,?) ON CONFLICT DO NOTHING")) {
                    st.setObject(1, inicio); st.setObject(2, inicio.plusDays(1)); st.executeUpdate();
                }
                try (PreparedStatement st = c.prepareStatement("""
                    INSERT INTO paciente(ci,nombre,fecha_nacimiento,sexo,direccion,telefono) VALUES (?,?,?,?,?,?)
                    ON CONFLICT(ci) DO UPDATE SET nombre=excluded.nombre,fecha_nacimiento=excluded.fecha_nacimiento,
                    sexo=excluded.sexo,direccion=excluded.direccion,telefono=excluded.telefono
                    """)) {
                    st.setString(1,paciente.ci()); st.setString(2,paciente.nombre()); st.setDate(3,Date.valueOf(paciente.fechaNacimiento()));
                    st.setString(4,paciente.sexo()); st.setString(5,paciente.direccion()); st.setString(6,paciente.telefono()); st.executeUpdate();
                }
                long numero;
                try (PreparedStatement st = c.prepareStatement("""
                    INSERT INTO llegada(ci,fecha_hora_llegada,motivo_consulta,nivel_triaje,embarazada,estado,inicio_guardia)
                    VALUES (?,?,?,?,?,'EN_ESPERA',?) RETURNING id_llegada
                    """)) {
                    st.setString(1,paciente.ci()); st.setObject(2,instante); st.setString(3,motivo.trim());
                    st.setString(4,nivel.name()); st.setBoolean(5,embarazada); st.setObject(6,inicio);
                    try(ResultSet rs=st.executeQuery()){rs.next();numero=rs.getLong(1);}
                }
                c.commit();
                return new Llegada(numero,paciente,instante,nivel,embarazada,EstadoLlegada.EN_ESPERA);
            } catch(SQLException | RuntimeException ex) { rollback(c,ex); throw ex; }
        }
    }

    @Override
    public Llegada llamarSiguiente(String codigoMedico, LocalDateTime instante) throws SQLException {
        if(codigoMedico==null || codigoMedico.isBlank() || instante==null) throw new IllegalArgumentException("Indique médico y hora de inicio.");
        try(Connection c=dataSource.getConnection()) {
            c.setAutoCommit(false);
            try {
                bloquearCola(c);
                try (PreparedStatement st = c.prepareStatement(
                        "SELECT 1 FROM atencion WHERE codigo_medico=? AND hora_fin IS NULL LIMIT 1")) {
                    st.setString(1, codigoMedico);
                    try (ResultSet rs = st.executeQuery()) {
                        if (rs.next()) {
                            throw new IllegalStateException("Finalice sus atenciones abiertas antes de llamar al siguiente paciente.");
                        }
                    }
                }
                Llegada llegada;
                try(PreparedStatement st=c.prepareStatement(DATOS_LLEGADA + """
                    JOIN nivel_triaje n ON n.codigo=l.nivel_triaje
                    WHERE l.estado='EN_ESPERA' ORDER BY n.orden,
                    (l.embarazada OR age(l.fecha_hora_llegada::date,p.fecha_nacimiento)>=interval '76 years') DESC,
                    l.fecha_hora_llegada,l.id_llegada LIMIT 1 FOR UPDATE OF l
                    """ ); ResultSet rs=st.executeQuery()) {
                    if(!rs.next()){c.commit();return null;}
                    llegada = leerLlegada(rs, EstadoLlegada.EN_ATENCION);
                }
                if(instante.isBefore(llegada.fechaHora())) throw new IllegalArgumentException("La atención no puede comenzar antes de la llegada.");
                try(PreparedStatement st=c.prepareStatement("INSERT INTO atencion(id_llegada,codigo_medico,hora_inicio) VALUES (?,?,?)")) {
                    st.setLong(1,llegada.numero());st.setString(2,codigoMedico);st.setObject(3,instante);st.executeUpdate();
                }
                try(PreparedStatement st=c.prepareStatement("UPDATE llegada SET estado='EN_ATENCION' WHERE id_llegada=?")){st.setLong(1,llegada.numero());st.executeUpdate();}
                c.commit(); return llegada;
            } catch(SQLException | RuntimeException ex){rollback(c,ex);throw ex;}
        }
    }

    @Override
    public void finalizarAtencion(long numero,String codigoMedico,int diagnostico,String tratamiento,String destino,String presuntivo,LocalDateTime instante) throws SQLException {
        if (diagnostico <= 0) throw new IllegalArgumentException("Seleccione un diagnóstico válido.");
        finalizarAtencion(numero, codigoMedico, diagnostico, null, tratamiento, destino, presuntivo, instante);
    }

    @Override
    public void finalizarAtencion(long numero, String codigoMedico, String diagnostico, String tratamiento,
                                  String destino, String presuntivo, LocalDateTime instante) throws SQLException {
        if (diagnostico == null || diagnostico.isBlank() || diagnostico.trim().length() > 120) {
            throw new IllegalArgumentException("Indique un diagnóstico de hasta 120 caracteres.");
        }
        finalizarAtencion(numero, codigoMedico, 0, diagnostico.trim(), tratamiento, destino, presuntivo, instante);
    }

    private void finalizarAtencion(long numero, String codigoMedico, int idDiagnostico, String nombreDiagnostico,
                                  String tratamiento, String destino, String presuntivo, LocalDateTime instante) throws SQLException {
        if(numero<=0 || codigoMedico==null || codigoMedico.isBlank() || tratamiento==null || tratamiento.isBlank() || instante==null
                || !("ALTA".equals(destino)||"REMISION".equals(destino)||"OBSERVACION".equals(destino))
                || ("REMISION".equals(destino)&&(presuntivo==null||presuntivo.isBlank()))) throw new IllegalArgumentException("Complete el resultado de atención; la remisión requiere diagnóstico presuntivo.");
        try(Connection c=dataSource.getConnection()){
            c.setAutoCommit(false);
            try {
                bloquearCola(c);
                int diagnostico = nombreDiagnostico == null ? idDiagnostico : obtenerOCrearDiagnostico(c, nombreDiagnostico);
                try(PreparedStatement st=c.prepareStatement("""
                    UPDATE atencion a SET hora_fin=?,id_diagnostico=?,tratamiento=?,destino=?,diagnostico_presuntivo=?
                    FROM llegada l
                    WHERE a.id_llegada=l.id_llegada AND a.id_llegada=? AND a.codigo_medico=?
                        AND a.hora_fin IS NULL AND a.hora_inicio BETWEEN l.fecha_hora_llegada AND ?
                    """)) {
                    st.setObject(1,instante);st.setInt(2,diagnostico);st.setString(3,tratamiento.trim());st.setString(4,destino);st.setString(5,presuntivo);
                    st.setLong(6,numero);st.setString(7,codigoMedico);st.setObject(8,instante);
                    if(st.executeUpdate()!=1) throw new IllegalStateException("La atención ya no está abierta para este médico o sus horarios son inválidos.");
                }
                try(PreparedStatement st=c.prepareStatement("UPDATE llegada SET estado='ATENDIDO' WHERE id_llegada=? AND estado='EN_ATENCION'")){
                    st.setLong(1,numero);if(st.executeUpdate()!=1) throw new SQLException("La llegada no está en atención.");
                }
                c.commit();
            }catch(SQLException | RuntimeException ex){rollback(c,ex);throw ex;}
        }
    }

    private int obtenerOCrearDiagnostico(Connection c, String nombre) throws SQLException {
        try (PreparedStatement st = c.prepareStatement("""
                INSERT INTO diagnostico(nombre) VALUES (?) ON CONFLICT(nombre) DO NOTHING RETURNING id_diagnostico
                """)) {
            st.setString(1, nombre);
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        }
        try (PreparedStatement st = c.prepareStatement("SELECT id_diagnostico FROM diagnostico WHERE nombre=?")) {
            st.setString(1, nombre);
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
                throw new SQLException("No se pudo recuperar el diagnóstico.");
            }
        }
    }

    private static void bloquearCola(Connection c) throws SQLException {
        try(PreparedStatement st=c.prepareStatement("SELECT pg_advisory_xact_lock(8031)")){st.execute();}
    }
    private static void rollback(Connection c,Exception original) {
        try{c.rollback();}catch(SQLException error){original.addSuppressed(error);}
    }

    @Override
    public Llegada[] cargarEnEspera() throws SQLException {
        try (Connection c = dataSource.getConnection(); PreparedStatement st = c.prepareStatement(
                DATOS_LLEGADA + "WHERE l.estado='EN_ESPERA' ORDER BY l.id_llegada")) {
            return leerLlegadas(st, EstadoLlegada.EN_ESPERA);
        }
    }

    public Map<Long, Integer> cargarMinutosEsperaDemo() throws SQLException {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            try (ResultSet tabla = st.executeQuery(
                    "SELECT to_regclass(format('%I.espera_demo', current_schema())) IS NOT NULL")) {
                if (!tabla.next() || !tabla.getBoolean(1)) return Map.of();
            }

            Map<Long, Integer> minutos = new HashMap<>();
            try (ResultSet filas = st.executeQuery("SELECT id_llegada, minutos_iniciales FROM espera_demo")) {
                while (filas.next()) minutos.put(filas.getLong(1), filas.getInt(2));
            }
            return minutos;
        }
    }

    @Override
    public Llegada[] cargarAtencionesAbiertas(String codigoMedico) throws SQLException {
        try (Connection c = dataSource.getConnection(); PreparedStatement st = c.prepareStatement(DATOS_LLEGADA + """
                JOIN atencion a ON a.id_llegada=l.id_llegada
                WHERE a.codigo_medico=? AND a.hora_fin IS NULL AND l.estado='EN_ATENCION'
                ORDER BY a.hora_inicio,l.id_llegada
                """)) {
            st.setString(1, codigoMedico);
            return leerLlegadas(st, EstadoLlegada.EN_ATENCION);
        }
    }

    private Llegada[] leerLlegadas(PreparedStatement st, EstadoLlegada estado) throws SQLException {
        try (ResultSet rs = st.executeQuery()) {
            Llegada[] datos = new Llegada[16];
            int n = 0;
            while (rs.next()) {
                if (n == datos.length) datos = Arrays.copyOf(datos, n * 2);
                datos[n++] = leerLlegada(rs, estado);
            }
            return Arrays.copyOf(datos, n);
        }
    }

    private static Paciente leerPaciente(ResultSet rs) throws SQLException {
        return new Paciente(rs.getString("ci").trim(), rs.getString("nombre"),
                rs.getObject("fecha_nacimiento", java.time.LocalDate.class), rs.getString("sexo"),
                rs.getString("direccion"), rs.getString("telefono"));
    }

    private static Llegada leerLlegada(ResultSet rs, EstadoLlegada estado) throws SQLException {
        return new Llegada(rs.getLong("id_llegada"), leerPaciente(rs),
                rs.getObject("fecha_hora_llegada", LocalDateTime.class),
                NivelTriaje.valueOf(rs.getString("nivel_triaje")), rs.getBoolean("embarazada"), estado);
    }

    @Override
    public String[] cargarDiagnosticos() throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement st = c.prepareStatement("SELECT nombre FROM diagnostico ORDER BY nombre");
             ResultSet rs = st.executeQuery()) {
            String[] datos = new String[16];
            int n = 0;
            while (rs.next()) {
                if (n == datos.length) datos = Arrays.copyOf(datos, n * 2);
                datos[n++] = rs.getString(1);
            }
            return Arrays.copyOf(datos, n);
        }
    }

    @Override
    public String[][] consultarReporte(ReporteGuardia reporte, LocalDateTime inicioGuardia) throws SQLException {
        try (Connection c = dataSource.getConnection(); PreparedStatement st = c.prepareStatement(reporte.sql())) {
            st.setObject(1, inicioGuardia);
            try (ResultSet rs = st.executeQuery()) {
                String[][] filas = new String[16][];
                int n = 0;
                int columnas = rs.getMetaData().getColumnCount();
                while (rs.next()) {
                    if (n == filas.length) filas = Arrays.copyOf(filas, n * 2);
                    String[] fila = new String[columnas];
                    for (int i = 0; i < columnas; i++) fila[i] = rs.getString(i + 1);
                    filas[n++] = fila;
                }
                return Arrays.copyOf(filas, n);
            }
        }
    }

    @Override
    public void reclasificarPersistida(long numero, NivelTriaje anterior, NivelTriaje nuevo,
                                       String motivo, LocalDateTime instante) throws SQLException {
        if (numero <= 0 || anterior == null || nuevo == null || nuevo.orden() >= anterior.orden()
                || motivo == null || motivo.isBlank() || instante == null) {
            throw new IllegalArgumentException("Indique una llegada válida, un aumento de prioridad y su motivo.");
        }
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(false);
            try {
                bloquearCola(c);
                try (PreparedStatement st = c.prepareStatement(
                        "SELECT nivel_triaje,estado,fecha_hora_llegada FROM llegada WHERE id_llegada=? FOR UPDATE")) {
                    st.setLong(1, numero);
                    try (ResultSet rs = st.executeQuery()) {
                        if (!rs.next() || !rs.getString("estado").equals("EN_ESPERA")
                                || !rs.getString("nivel_triaje").equals(anterior.name())) {
                            throw new SQLException("La llegada cambió o ya no está en espera. Actualice la sala.", "40001");
                        }
                        if (instante.isBefore(rs.getObject("fecha_hora_llegada", LocalDateTime.class))) {
                            throw new IllegalArgumentException("La reclasificación no puede ser anterior a la llegada.");
                        }
                    }
                }
                try (PreparedStatement st = c.prepareStatement("UPDATE llegada SET nivel_triaje=? WHERE id_llegada=?")) {
                    st.setString(1, nuevo.name()); st.setLong(2, numero);
                    if (st.executeUpdate() != 1) throw new SQLException("No se pudo actualizar la llegada.");
                }
                try (PreparedStatement st = c.prepareStatement("""
                        INSERT INTO reclasificacion(id_llegada,nivel_anterior,nivel_nuevo,fecha_hora,motivo)
                        VALUES (?,?,?,?,?)
                        """)) {
                    st.setLong(1, numero); st.setString(2, anterior.name()); st.setString(3, nuevo.name());
                    st.setObject(4, instante); st.setString(5, motivo.trim());
                    st.executeUpdate();
                }
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                try { c.rollback(); } catch (SQLException rollback) { ex.addSuppressed(rollback); }
                throw ex;
            }
        }
    }
}
