package cu.policlinico.modelo;

import java.time.LocalDateTime;

public record Llegada(long numero, Paciente paciente, LocalDateTime fechaHora,
                      NivelTriaje nivel, boolean embarazada, EstadoLlegada estado) {
    public Llegada {
        if (numero <= 0 || paciente == null || fechaHora == null || nivel == null || estado == null) {
            throw new IllegalArgumentException("Complete los datos válidos de la llegada.");
        }
        paciente.edadEn(fechaHora.toLocalDate());
    }

    public boolean esPreferente() {
        return embarazada || paciente.edadEn(fechaHora.toLocalDate()) > 75;
    }

    public void validarReclasificacion(NivelTriaje nuevo) {
        if (estado != EstadoLlegada.EN_ESPERA) {
            throw new IllegalArgumentException("Solo se reclasifican llegadas en espera.");
        }
        if (nuevo == null || nuevo.orden() >= nivel.orden()) {
            throw new IllegalArgumentException("La reclasificación debe aumentar la prioridad.");
        }
    }

    public Llegada conNivel(NivelTriaje nuevo) {
        validarReclasificacion(nuevo);
        return new Llegada(numero, paciente, fechaHora, nuevo, embarazada, estado);
    }
}
