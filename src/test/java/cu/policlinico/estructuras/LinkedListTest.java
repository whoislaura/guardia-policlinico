package cu.policlinico.estructuras;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LinkedListTest {
    @Test void listaVacia() {
        IList<String> lista = new LinkedList<>();
        assertTrue(lista.isEmpty());
        assertEquals(0, lista.size());
        assertThrows(UnsupportedOperationException.class, () -> lista.get(0));
        assertThrows(UnsupportedOperationException.class, () -> lista.remove(0));
    }

    @Test void unElemento() {
        IList<String> lista = new LinkedList<>();
        lista.add("Ana");
        assertFalse(lista.isEmpty());
        assertEquals(1, lista.size());
        assertEquals("Ana", lista.get(0));
        assertEquals("Ana", lista.remove(0));
        assertTrue(lista.isEmpty());
    }

    @Test void insertarYEliminarAlInicioMedioYFinal() {
        IList<Integer> lista = new LinkedList<>();
        lista.add(2);
        lista.add(1, 0);
        lista.add(4);
        lista.add(3, 2);
        for (int i = 0; i < 4; i++) assertEquals(i + 1, lista.get(i));
        assertEquals(2, lista.remove(1));
        assertEquals(4, lista.remove(2));
        assertEquals(1, lista.remove(0));
        assertEquals(3, lista.remove(0));
        assertTrue(lista.isEmpty());
        assertEquals(0, lista.size());
    }

    @Test void indicesInvalidosNoModificanLaLista() {
        IList<String> lista = new LinkedList<>();
        lista.add("Ana");
        assertThrows(UnsupportedOperationException.class, () -> lista.add("B", -1));
        assertThrows(UnsupportedOperationException.class, () -> lista.add("B", 2));
        assertThrows(UnsupportedOperationException.class, () -> lista.get(-1));
        assertThrows(UnsupportedOperationException.class, () -> lista.get(1));
        assertThrows(UnsupportedOperationException.class, () -> lista.remove(-1));
        assertThrows(UnsupportedOperationException.class, () -> lista.remove(1));
        assertEquals(1, lista.size());
        assertEquals("Ana", lista.get(0));
    }

    @Test void clearReiniciaTamanoYPermiteReutilizarLaLista() {
        IList<String> lista = new LinkedList<>();
        lista.add("A");
        lista.add("B");
        lista.clear();
        assertTrue(lista.isEmpty());
        assertEquals(0, lista.size());
        lista.add("C", 0);
        assertEquals("C", lista.remove(0));
        lista.clear();
        assertEquals(0, lista.size());
    }

    @Test void nodosGuardanInformacionYEnlace() {
        Node<String> primero = new Node<>("A");
        Node<String> segundo = new Node<>("B", primero);
        assertNull(primero.getNext());
        assertSame(primero, segundo.getNext());
        primero.setInfo("C");
        primero.setNext(segundo);
        assertEquals("C", primero.getInfo());
        assertSame(segundo, primero.getNext());
    }
}
