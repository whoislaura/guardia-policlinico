package cu.policlinico.interfaz;

import cu.policlinico.modelo.Llegada;
import cu.policlinico.modelo.NivelTriaje;
import cu.policlinico.modelo.Paciente;
import cu.policlinico.servicio.ServicioGuardia;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.function.Supplier;

public final class ControladorGuardia {
    private final ServicioGuardia servicio;

    public ControladorGuardia(ServicioGuardia servicio) {
        if (servicio == null) throw new IllegalArgumentException("Configure el servicio de guardia.");
        this.servicio = servicio;
    }

    public String registrarLlegada(String ci, String nombre, String nacimiento, String sexo,
                                   String direccion, String telefono, String motivo, String nivel,
                                   boolean embarazada) {
        return ejecutar(() -> {
            LocalDate fecha;
            try {
                fecha = LocalDate.parse(texto(nacimiento));
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("Introduzca la fecha de nacimiento como AAAA-MM-DD.");
            }
            Paciente paciente = new Paciente(texto(ci), texto(nombre), fecha, texto(sexo),
                    texto(direccion), texto(telefono));
            Llegada llegada = servicio.registrarLlegada(paciente, motivo, nivel(nivel), embarazada);
            return "Llegada " + llegada.numero() + " registrada en espera.";
        });
    }

    public String reclasificar(String ci, String nuevoNivel, String motivo) {
        return ejecutar(() -> {
            servicio.reclasificar(texto(ci), nivel(nuevoNivel), motivo);
            return "Llegada reclasificada. La espera está actualizada.";
        });
    }

    public String llamarSiguiente() {
        return ejecutar(() -> {
            Llegada llegada = servicio.llamarSiguiente();
            return llegada == null ? "No hay pacientes en espera."
                    : "Llegada " + llegada.numero() + " en atención: " + llegada.paciente().nombre() + ".";
        });
    }

    public String finalizarAtencion(String numero, String diagnostico, String tratamiento,
                                    String destino, String presuntivo) {
        return ejecutar(() -> {
            long llegada;
            int codigo;
            try {
                llegada = Long.parseLong(texto(numero));
                codigo = Integer.parseInt(texto(diagnostico));
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("La llegada y el diagnóstico deben ser números enteros válidos.");
            }
            servicio.finalizarAtencion(llegada, codigo, tratamiento,
                    texto(destino).toUpperCase(Locale.ROOT), presuntivo);
            return "Atención finalizada. Llegada " + llegada + " atendida.";
        });
    }

    public String consultarEspera() {
        return ejecutar(() -> {
            Llegada[] llegadas = servicio.consultarEspera();
            if (llegadas.length == 0) return "No hay pacientes en espera.";
            StringBuilder salida = new StringBuilder("Pacientes en espera: " + llegadas.length);
            for (Llegada llegada : llegadas) {
                salida.append('\n').append(llegada.numero()).append(" | ")
                        .append(llegada.nivel()).append(" | ").append(llegada.paciente().nombre())
                        .append(llegada.esPreferente() ? " | preferente" : "");
            }
            return salida.toString();
        });
    }

    public String actualizarEspera() {
        return ejecutar(() -> {
            servicio.reconstruirEspera();
            return "Espera actualizada.";
        });
    }

    private static NivelTriaje nivel(String valor) {
        try {
            return NivelTriaje.valueOf(texto(valor).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Seleccione ROJO, AMARILLO o VERDE.");
        }
    }

    private static String texto(String valor) { return valor == null ? "" : valor.trim(); }

    private static String ejecutar(Supplier<String> accion) {
        try {
            return accion.get();
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            return "Error: " + ex.getMessage();
        }
    }
}
