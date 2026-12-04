import javax.sql.DataSource;
import java.sql.*;
import java.time.LocalDateTime;

public final class LlegadaJdbcDAO implements LlegadaDAO {
    private final DataSource dataSource;

    public LlegadaJdbcDAO(DataSource dataSource) {
        if (dataSource == null) throw new IllegalArgumentException("Configure la conexión a la base de datos.");
        this.dataSource = dataSource;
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
                    st.setTimestamp(1, Timestamp.valueOf(inicio)); st.setTimestamp(2, Timestamp.valueOf(inicio.plusDays(1))); st.executeUpdate();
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
                    st.setString(1,paciente.ci()); st.setTimestamp(2,Timestamp.valueOf(instante)); st.setString(3,motivo.trim());
                    st.setString(4,nivel.name()); st.setBoolean(5,embarazada); st.setTimestamp(6,Timestamp.valueOf(inicio));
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
                // Serializa llamadas para seleccionar un único frente por transacción.

                Llegada llegada;
                try(PreparedStatement st=c.prepareStatement("""
                    SELECT l.*,p.nombre,p.fecha_nacimiento,p.sexo,p.direccion,p.telefono FROM llegada l
                    JOIN paciente p ON p.ci=l.ci JOIN nivel_triaje n ON n.codigo=l.nivel_triaje
                    WHERE l.estado='EN_ESPERA' ORDER BY n.orden,
                    (l.embarazada OR age(l.fecha_hora_llegada::date,p.fecha_nacimiento)>=interval '76 years') DESC,
                    l.fecha_hora_llegada,l.id_llegada LIMIT 1 FOR UPDATE OF l
                    """ ); ResultSet rs=st.executeQuery()) {
                    if(!rs.next()){c.commit();return null;}
                    Paciente p=new Paciente(rs.getString("ci").trim(),rs.getString("nombre"),rs.getDate("fecha_nacimiento").toLocalDate(),rs.getString("sexo"),rs.getString("direccion"),rs.getString("telefono"));
                    llegada=new Llegada(rs.getLong("id_llegada"),p,rs.getTimestamp("fecha_hora_llegada").toLocalDateTime(),NivelTriaje.valueOf(rs.getString("nivel_triaje")),rs.getBoolean("embarazada"),EstadoLlegada.EN_ATENCION);
                }
                if(instante.isBefore(llegada.fechaHora())) throw new IllegalArgumentException("La atención no puede comenzar antes de la llegada.");
                try(PreparedStatement st=c.prepareStatement("INSERT INTO atencion(id_llegada,codigo_medico,hora_inicio) VALUES (?,?,?)")) {
                    st.setLong(1,llegada.numero());st.setString(2,codigoMedico);st.setTimestamp(3,Timestamp.valueOf(instante));st.executeUpdate();
                }
                try(PreparedStatement st=c.prepareStatement("UPDATE llegada SET estado='EN_ATENCION' WHERE id_llegada=?")){st.setLong(1,llegada.numero());st.executeUpdate();}
                c.commit(); return llegada;
            } catch(SQLException | RuntimeException ex){rollback(c,ex);throw ex;}
        }
    }

    @Override
    public void finalizarAtencion(long numero,String codigoMedico,int diagnostico,String tratamiento,String destino,String presuntivo,LocalDateTime instante) throws SQLException {
        if(numero<=0 || codigoMedico==null || codigoMedico.isBlank() || diagnostico<=0 || tratamiento==null || tratamiento.isBlank() || instante==null
                || !("ALTA".equals(destino)||"REMISION".equals(destino)||"OBSERVACION".equals(destino))
                || ("REMISION".equals(destino)&&(presuntivo==null||presuntivo.isBlank()))) throw new IllegalArgumentException("Complete el resultado de atención; la remisión requiere diagnóstico presuntivo.");
        try(Connection c=dataSource.getConnection()){
            c.setAutoCommit(false);
            try {
                bloquearCola(c);
                try(PreparedStatement st=c.prepareStatement("""
                    UPDATE atencion SET hora_fin=?,id_diagnostico=?,tratamiento=?,destino=?,diagnostico_presuntivo=?
                    WHERE id_llegada=? AND codigo_medico=? AND hora_fin IS NULL AND hora_inicio<=?
                    """)) {
                    st.setTimestamp(1,Timestamp.valueOf(instante));st.setInt(2,diagnostico);st.setString(3,tratamiento.trim());st.setString(4,destino);st.setString(5,presuntivo);
                    st.setLong(6,numero);st.setString(7,codigoMedico);st.setTimestamp(8,Timestamp.valueOf(instante));
                    if(st.executeUpdate()!=1) throw new SQLException("No existe una atención abierta de ese médico o la hora final es inválida.");
                }
                try(PreparedStatement st=c.prepareStatement("UPDATE llegada SET estado='ATENDIDO' WHERE id_llegada=? AND estado='EN_ATENCION'")){
                    st.setLong(1,numero);if(st.executeUpdate()!=1) throw new SQLException("La llegada no está en atención.");
                }
                c.commit();
            }catch(SQLException | RuntimeException ex){rollback(c,ex);throw ex;}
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
        String sql = """
            SELECT l.id_llegada,l.fecha_hora_llegada,l.nivel_triaje,l.embarazada,l.estado,
                   p.ci,p.nombre,p.fecha_nacimiento,p.sexo,p.direccion,p.telefono
            FROM llegada l JOIN paciente p ON p.ci=l.ci
            WHERE l.estado='EN_ESPERA' ORDER BY l.id_llegada
            """;
        try (Connection c = dataSource.getConnection(); PreparedStatement st = c.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            Llegada[] datos = new Llegada[16];
            int n = 0;
            while (rs.next()) {
                if (n == datos.length) {
                    Llegada[] ampliado = new Llegada[datos.length * 2];
                    System.arraycopy(datos, 0, ampliado, 0, n);
                    datos = ampliado;
                }
                Paciente p = new Paciente(rs.getString("ci").trim(), rs.getString("nombre"),
                    rs.getDate("fecha_nacimiento").toLocalDate(), rs.getString("sexo"),
                    rs.getString("direccion"), rs.getString("telefono"));
                datos[n++] = new Llegada(rs.getLong("id_llegada"), p,
                    rs.getTimestamp("fecha_hora_llegada").toLocalDateTime(),
                    NivelTriaje.valueOf(rs.getString("nivel_triaje")), rs.getBoolean("embarazada"),
                    EstadoLlegada.valueOf(rs.getString("estado")));
            }
            Llegada[] resultado = new Llegada[n];
            System.arraycopy(datos, 0, resultado, 0, n);
            return resultado;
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
                        if (instante.isBefore(rs.getTimestamp("fecha_hora_llegada").toLocalDateTime())) {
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
                    st.setTimestamp(4, Timestamp.valueOf(instante)); st.setString(5, motivo.trim());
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
