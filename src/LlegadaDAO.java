import java.sql.SQLException;
import java.time.LocalDateTime;

public interface LlegadaDAO {
    Llegada registrarLlegada(Paciente paciente, String motivo, NivelTriaje nivel, boolean embarazada, LocalDateTime instante) throws SQLException;
    Llegada llamarSiguiente(String codigoMedico, LocalDateTime instante) throws SQLException;
    void finalizarAtencion(long numero, String codigoMedico, int diagnostico, String tratamiento, String destino, String presuntivo, LocalDateTime instante) throws SQLException;
    Llegada[] cargarEnEspera() throws SQLException;
    void reclasificarPersistida(long numero, NivelTriaje anterior, NivelTriaje nuevo,
                               String motivo, LocalDateTime instante) throws SQLException;
}
