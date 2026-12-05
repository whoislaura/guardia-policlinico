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

    public int edadEn(LocalDate fecha) {
        if (fecha == null || fecha.isBefore(fechaNacimiento)) {
            throw new IllegalArgumentException("El nacimiento no puede ser posterior a la llegada.");
        }
        return Period.between(fechaNacimiento, fecha).getYears();
    }
}
