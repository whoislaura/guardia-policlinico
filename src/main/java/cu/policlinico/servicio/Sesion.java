package cu.policlinico.servicio;

public final class Sesion implements AutoCloseable {
    private final String nombre;
    private final String rol;
    private final String codigoMedico;
    private volatile boolean activa = true;

    Sesion(String nombre, String rol, String codigoMedico) {
        if (nombre == null || nombre.isBlank()
                || !("ENFERMERA".equals(rol) || "MEDICO".equals(rol) || "DIRECTOR".equals(rol))
                || ("MEDICO".equals(rol) && (codigoMedico == null || codigoMedico.isBlank()))) {
            throw new IllegalArgumentException("La cuenta tiene una configuración inválida.");
        }
        this.nombre = nombre;
        this.rol = rol;
        this.codigoMedico = codigoMedico;
    }

    public String nombre() { return nombre; }
    public String rol() { return rol; }
    public String codigoMedico() { return codigoMedico; }

    public void exigirActiva() {
        if (!activa) throw new SecurityException("Inicie sesión para continuar.");
    }

    public void exigirRol(String requerido) {
        exigirActiva();
        if (!rol.equals(requerido)) {
            throw new SecurityException("No tiene permiso para realizar esta operación.");
        }
    }

    @Override
    public void close() { activa = false; }
}
