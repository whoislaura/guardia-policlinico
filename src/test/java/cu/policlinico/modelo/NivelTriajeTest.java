package cu.policlinico.modelo;

import java.time.Duration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NivelTriajeTest {
    @Test
    void amarilloAlertaSoloDespuesDeTreintaMinutos() {
        Duration limite = Duration.ofMinutes(30);
        assertFalse(NivelTriaje.AMARILLO.requiereAlerta(limite.minusSeconds(1)));
        assertFalse(NivelTriaje.AMARILLO.requiereAlerta(limite));
        assertTrue(NivelTriaje.AMARILLO.requiereAlerta(limite.plusSeconds(1)));
    }

    @Test
    void verdeAlertaSoloDespuesDeDosHoras() {
        Duration limite = Duration.ofHours(2);
        assertFalse(NivelTriaje.VERDE.requiereAlerta(limite.minusSeconds(1)));
        assertFalse(NivelTriaje.VERDE.requiereAlerta(limite));
        assertTrue(NivelTriaje.VERDE.requiereAlerta(limite.plusSeconds(1)));
    }

    @Test
    void rojoNoUsaUmbralDeEspera() {
        assertFalse(NivelTriaje.ROJO.requiereAlerta(Duration.ZERO));
        assertFalse(NivelTriaje.ROJO.requiereAlerta(Duration.ofHours(3)));
    }
}
