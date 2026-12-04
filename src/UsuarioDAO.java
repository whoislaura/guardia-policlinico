import java.sql.SQLException;

public interface UsuarioDAO {
    UsuarioCuenta buscarActivo(String nombre) throws SQLException;
}
