package cu.policlinico.servicio;

public final class OperacionConfirmadaException extends IllegalStateException {
    public OperacionConfirmadaException(Throwable causa) {
        super("La operación se guardó, pero no se pudo actualizar la espera. "
                + "Reconecte y consulte los datos; no repita la operación.", causa);
    }
}
