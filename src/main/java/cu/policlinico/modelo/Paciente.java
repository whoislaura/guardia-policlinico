package cu.policlinico.modelo;

import java.time.LocalDate;
import java.time.Period;

public record Paciente(String ci, String nombre, LocalDate fechaNacimiento,
                       String sexo, String direccion, String telefono) {
    public Paciente {
        if (ci == null || !ci.matches("[0-9]{11}")) {
            throw new IllegalArgumentException("El carné debe contener 11 dígitos.");
        }
        if (nombre == null || nombre.isBlank() || fechaNacimiento == null
                || sexo == null || sexo.isBlank() || direccion == null || direccion.isBlank()
                || telefono == null || telefono.isBlank()) {
            throw new IllegalArgumentException("Complete los datos del paciente.");
        }
    }

    public void validarRegistro() {
        validarNombre(nombre);
        validarTelefono(telefono);
        validarSexo(sexo);
    }

    public static void validarSexo(String sexo) {
        if (!"F".equals(sexo) && !"M".equals(sexo) && !"X".equals(sexo)) {
            throw new IllegalArgumentException("Seleccione F, M o X como sexo.");
        }
    }

    public static void validarNombre(String nombre) {
        if (nombre == null || nombre.isBlank() || nombre.trim().length() > 100
                || !nombre.trim().matches("\\p{L}(?:[\\p{L} '\\-]*\\p{L})?")) {
            throw new IllegalArgumentException("El nombre debe tener hasta 100 caracteres: letras, espacios, apóstrofos o guiones.");
        }
    }

    public static void validarTelefono(String telefono) {
        if (telefono == null || telefono.length() > 20 || !telefono.matches("\\+?[0-9]+")) {
            throw new IllegalArgumentException("El teléfono debe tener hasta 20 caracteres: dígitos y un + inicial opcional.");
        }
    }

    public int edadEn(LocalDate fecha) {
        if (fecha == null || fecha.isBefore(fechaNacimiento)) {
            throw new IllegalArgumentException("El nacimiento no puede ser posterior a la llegada.");
        }
        return Period.between(fechaNacimiento, fecha).getYears();
    }
}
