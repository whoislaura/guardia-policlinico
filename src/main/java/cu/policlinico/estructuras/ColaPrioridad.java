package cu.policlinico.estructuras;

import cu.policlinico.modelo.EstadoLlegada;
import cu.policlinico.modelo.Llegada;
import cu.policlinico.modelo.NivelTriaje;

// shortcut: cola local de un hilo; coordinar servicio y BD al integrar clientes concurrentes.
public final class ColaPrioridad {
    private final LinkedList<Llegada> lista = new LinkedList<>();

    public boolean estaVacia() {
        return lista.isEmpty();
    }

    public int tamano() {
        return lista.size();
    }

    public Llegada frente() {
        return lista.isEmpty() ? null : lista.get(0);
    }

    public Llegada buscarPorCI(String ci) {
        for (Node<Llegada> actual = lista.getFirst(); actual != null; actual = actual.getNext()) {
            if (actual.getInfo().paciente().ci().equals(ci)) {
                return actual.getInfo();
            }
        }
        return null;
    }

    public void insertar(Llegada llegada) {
        if (llegada == null || llegada.estado() != EstadoLlegada.EN_ESPERA) {
            throw new IllegalArgumentException("La cola solo admite llegadas en espera.");
        }
        for (Node<Llegada> actual = lista.getFirst(); actual != null; actual = actual.getNext()) {
            if (actual.getInfo().numero() == llegada.numero()
                    || actual.getInfo().paciente().ci().equals(llegada.paciente().ci())) {
                throw new IllegalArgumentException("Este paciente o llegada ya está en espera.");
            }
        }
        insertarOrdenada(llegada);
    }

    private void insertarOrdenada(Llegada llegada) {
        int index = 0;
        Node<Llegada> cursor = lista.getFirst();
        while (cursor != null && !antesDe(llegada, cursor.getInfo())) {
            index++;
            cursor = cursor.getNext();
        }
        lista.add(llegada, index);
    }

    private boolean antesDe(Llegada a, Llegada b) {
        if (a.nivel() != b.nivel()) {
            return a.nivel().orden() < b.nivel().orden();
        }
        if (a.esPreferente() != b.esPreferente()) {
            return a.esPreferente();
        }
        int tiempo = a.fechaHora().compareTo(b.fechaHora());
        return tiempo < 0 || (tiempo == 0 && a.numero() < b.numero());
    }

    public Llegada extraer() {
        return lista.isEmpty() ? null : lista.remove(0);
    }

    public void reclasificar(String ci, NivelTriaje nuevo) {
        int index = 0;
        Node<Llegada> actual = lista.getFirst();
        while (actual != null && !actual.getInfo().paciente().ci().equals(ci)) {
            index++;
            actual = actual.getNext();
        }
        if (actual == null) {
            throw new IllegalArgumentException("No hay una llegada en espera para este carné.");
        }
        Llegada reclasificada = actual.getInfo().conNivel(nuevo);
        lista.remove(index);
        insertarOrdenada(reclasificada);
    }

    public Llegada[] aArreglo() {
        Llegada[] llegadas = new Llegada[lista.size()];
        int i = 0;
        for (Node<Llegada> actual = lista.getFirst(); actual != null; actual = actual.getNext()) {
            llegadas[i++] = actual.getInfo();
        }
        return llegadas;
    }
}
