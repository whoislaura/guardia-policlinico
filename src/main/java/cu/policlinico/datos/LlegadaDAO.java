package cu.policlinico.datos;

import cu.policlinico.modelo.Llegada;
import cu.policlinico.modelo.NivelTriaje;
import cu.policlinico.modelo.Paciente;

import java.sql.SQLException;
import java.time.LocalDateTime;

public interface LlegadaDAO {
    Paciente buscarPaciente(String ci) throws SQLException;
    Llegada registrarLlegada(Paciente paciente, String motivo, NivelTriaje nivel, boolean embarazada, LocalDateTime instante) throws SQLException;
    Llegada llamarSiguiente(String codigoMedico, LocalDateTime instante) throws SQLException;
    void finalizarAtencion(long numero, String codigoMedico, int diagnostico, String tratamiento, String destino, String presuntivo, LocalDateTime instante) throws SQLException;
    void finalizarAtencion(long numero, String codigoMedico, String diagnostico, String tratamiento, String destino, String presuntivo, LocalDateTime instante) throws SQLException;
    Llegada[] cargarEnEspera() throws SQLException;
    Llegada[] cargarAtencionesAbiertas(String codigoMedico) throws SQLException;
    String[] cargarDiagnosticos() throws SQLException;
    String[][] consultarReporte(ReporteGuardia reporte, LocalDateTime inicioGuardia) throws SQLException;
    void reclasificarPersistida(long numero, NivelTriaje anterior, NivelTriaje nuevo,
                               String motivo, LocalDateTime instante) throws SQLException;
}
