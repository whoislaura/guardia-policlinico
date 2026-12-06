package cu.policlinico.modelo;

import java.time.Duration;

public enum NivelTriaje {
    ROJO(1), AMARILLO(2), VERDE(3);

    private final int orden;

    NivelTriaje(int orden) {
        this.orden = orden;
    }

    public int orden() {
        return orden;
    }

    public boolean requiereAlerta(Duration espera) {
        return switch (this) {
            case AMARILLO -> espera.compareTo(Duration.ofMinutes(30)) > 0;
            case VERDE -> espera.compareTo(Duration.ofHours(2)) > 0;
            case ROJO -> false;
        };
    }
}
