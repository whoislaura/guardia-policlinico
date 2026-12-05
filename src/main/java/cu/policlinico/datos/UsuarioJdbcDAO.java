package cu.policlinico.datos;

import javax.sql.DataSource;
import java.sql.*;

public final class UsuarioJdbcDAO implements UsuarioDAO {
    private final DataSource dataSource;
    public UsuarioJdbcDAO(DataSource dataSource) {
        if(dataSource==null) throw new IllegalArgumentException("Configure la conexión.");
        this.dataSource=dataSource;
    }
    public UsuarioCuenta buscarActivo(String nombre) throws SQLException {
        if(nombre==null || nombre.isBlank()) throw new IllegalArgumentException("Indique el usuario.");
        try(Connection c=dataSource.getConnection();PreparedStatement st=c.prepareStatement(
                "SELECT id_usuario,nombre_usuario,hash_contrasena,rol,codigo_medico FROM usuario WHERE nombre_usuario=? AND activo=true")) {
            st.setString(1,nombre.trim());
            try(ResultSet rs=st.executeQuery()) {
                return rs.next()? new UsuarioCuenta(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5)):null;
            }
        }
    }
}
