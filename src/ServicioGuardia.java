import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;

public final class ServicioGuardia {
    private final LlegadaDAO dao;
    private final Sesion sesion;
    private final Clock reloj;
    private ColaPrioridad cola = new ColaPrioridad();
    private boolean sincronizada;

    public ServicioGuardia(LlegadaDAO dao, Sesion sesion, Clock reloj) {
        if (dao == null || sesion == null || reloj == null) {
            throw new IllegalArgumentException("Configure persistencia, sesión y reloj.");
        }
        this.dao = dao;
        this.sesion = sesion;
        this.reloj = reloj;
        reconstruirEspera();
    }

    public void reconstruirEspera() {
        sesion.exigirActiva();
        sincronizada = false;
        try {
            cargarEspera();
        } catch (SQLException ex) {
            throw new IllegalStateException("No se pudo cargar la espera. Compruebe la conexión.", ex);
        }
    }

    private void cargarEspera() throws SQLException {
        ColaPrioridad nueva = new ColaPrioridad();
        for (Llegada llegada : dao.cargarEnEspera()) nueva.insertar(llegada);
        cola = nueva;
        sincronizada = true;
    }

    public Llegada[] consultarEspera() {
        sesion.exigirActiva();
        if (!"ENFERMERA".equals(sesion.rol()) && !"MEDICO".equals(sesion.rol())) {
            throw new SecurityException("No tiene permiso para consultar la espera asistencial.");
        }
        exigirSincronizada();
        return cola.aArreglo();
    }

    public boolean estaSincronizada() { return sincronizada; }

    public Llegada registrarLlegada(Paciente paciente, String motivo,
                                                 NivelTriaje nivel, boolean embarazada) {
        sesion.exigirRol("ENFERMERA");
        exigirSincronizada();
        if (paciente == null || nivel == null) {
            throw new IllegalArgumentException("Seleccione paciente y nivel de triaje.");
        }
        validarTexto(motivo, 300, "Indique un motivo de consulta de hasta 300 caracteres.");
        LocalDateTime instante = LocalDateTime.now(reloj);
        paciente.edadEn(instante.toLocalDate());
        try {
            Llegada llegada = dao.registrarLlegada(paciente, motivo.trim(), nivel, embarazada, instante);
            recargarTrasConfirmacion();
            return llegada;
        } catch (SQLException ex) {
            throw errorPersistencia("23505".equals(ex.getSQLState())
                    ? "Este paciente ya tiene una llegada en espera."
                    : "No se pudo registrar la llegada.", ex);
        }
    }

    public void reclasificar(String ci, NivelTriaje nuevo, String motivo) {
        sesion.exigirRol("ENFERMERA");
        exigirSincronizada();
        if (ci == null || !ci.matches("[0-9]{11}")) {
            throw new IllegalArgumentException("El carné debe contener 11 dígitos.");
        }
        validarTexto(motivo, 200, "Indique un motivo de reclasificación de hasta 200 caracteres.");
        Llegada llegada = cola.buscarPorCI(ci);
        if (llegada == null) {
            throw new IllegalArgumentException("No hay una llegada en espera para este carné.");
        }
        llegada.validarReclasificacion(nuevo);
        LocalDateTime instante = LocalDateTime.now(reloj);
        if (instante.isBefore(llegada.fechaHora())) {
            throw new IllegalArgumentException("La reclasificación no puede ser anterior a la llegada.");
        }
        try {
            dao.reclasificarPersistida(llegada.numero(), llegada.nivel(), nuevo, motivo.trim(), instante);
            recargarTrasConfirmacion();
        } catch (SQLException ex) {
            throw errorPersistencia("40001".equals(ex.getSQLState())
                    ? "La llegada cambió o ya no está en espera."
                    : "No se pudo guardar la reclasificación.", ex);
        }
    }

    public Llegada llamarSiguiente() {
        sesion.exigirRol("MEDICO");
        exigirSincronizada();
        try {
            Llegada llegada = dao.llamarSiguiente(sesion.codigoMedico(), LocalDateTime.now(reloj));
            recargarTrasConfirmacion();
            return llegada;
        } catch (SQLException ex) {
            throw errorPersistencia("No se pudo llamar al siguiente paciente.", ex);
        }
    }

    public void finalizarAtencion(long numero, int diagnostico, String tratamiento,
                                                String destino, String presuntivo) {
        sesion.exigirRol("MEDICO");
        exigirSincronizada();
        if (numero <= 0 || diagnostico <= 0) {
            throw new IllegalArgumentException("Seleccione una atención y un diagnóstico válidos.");
        }
        validarTexto(tratamiento, 500, "Indique un tratamiento de hasta 500 caracteres.");
        if (!("ALTA".equals(destino) || "REMISION".equals(destino) || "OBSERVACION".equals(destino))) {
            throw new IllegalArgumentException("Seleccione un destino válido.");
        }
        if ("REMISION".equals(destino)) {
            validarTexto(presuntivo, 300, "La remisión requiere diagnóstico presuntivo de hasta 300 caracteres.");
        } else if (presuntivo != null && presuntivo.trim().length() > 300) {
            throw new IllegalArgumentException("El diagnóstico presuntivo admite hasta 300 caracteres.");
        }
        try {
            dao.finalizarAtencion(numero, sesion.codigoMedico(), diagnostico, tratamiento.trim(), destino,
                    presuntivo == null || presuntivo.isBlank() ? null : presuntivo.trim(), LocalDateTime.now(reloj));
            recargarTrasConfirmacion();
        } catch (SQLException ex) {
            throw errorPersistencia("No se pudo finalizar la atención.", ex);
        }
    }

    private void recargarTrasConfirmacion() {
        sincronizada = false;
        try {
            cargarEspera();
        } catch (SQLException | RuntimeException ex) {
            throw new OperacionConfirmadaException(ex);
        }
    }

    private IllegalStateException errorPersistencia(String mensaje, SQLException causa) {
        sincronizada = false;
        try {
            cargarEspera();
        } catch (SQLException | RuntimeException recarga) {
            causa.addSuppressed(recarga);
        }
        return new IllegalStateException(mensaje
                + " Actualice y compruebe los datos antes de repetir la operación.", causa);
    }

    private void exigirSincronizada() {
        if (!sincronizada) {
            throw new IllegalStateException("La espera no está sincronizada. Reconecte antes de continuar.");
        }
    }

    private static void validarTexto(String texto, int maximo, String mensaje) {
        if (texto == null || texto.isBlank() || texto.trim().length() > maximo) {
            throw new IllegalArgumentException(mensaje);
        }
    }
}
