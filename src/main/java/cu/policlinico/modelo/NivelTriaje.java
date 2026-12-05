package cu.policlinico.modelo;

public enum NivelTriaje {
    ROJO(1), AMARILLO(2), VERDE(3);

    private final int orden;

    NivelTriaje(int orden) {
        this.orden = orden;
    }

    public int orden() {
        return orden;
    }
}
