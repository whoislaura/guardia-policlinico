package cu.policlinico.datos;

import java.sql.SQLException;

public interface UsuarioDAO {
    UsuarioCuenta buscarActivo(String nombre) throws SQLException;
}
