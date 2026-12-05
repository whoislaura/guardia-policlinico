package cu.policlinico.estructuras;

public class LinkedList<E> implements IList<E> {
    private Node<E> first;
    private int size;

    public LinkedList() {
        first = null;
        size = 0;
    }

    @Override
    public void add(E e) {
        add(e, size);
    }

    @Override
    public void add(E e, int index) {
        if (index < 0 || index > size) {
            throw new UnsupportedOperationException("Índice fuera de rango.");
        }
        if (index == 0) {
            first = new Node<>(e, first);
        } else {
            Node<E> cursor = first;
            for (int i = 0; i < index - 1; i++) cursor = cursor.getNext();
            cursor.setNext(new Node<>(e, cursor.getNext()));
        }
        size++;
    }

    @Override
    public E remove(int index) {
        comprobarIndice(index);
        Node<E> aux;
        if (index == 0) {
            aux = first;
            first = first.getNext();
        } else {
            Node<E> cursor = first;
            for (int i = 0; i < index - 1; i++) cursor = cursor.getNext();
            aux = cursor.getNext();
            cursor.setNext(aux.getNext());
        }
        size--;
        return aux.getInfo();
    }

    @Override
    public E get(int index) {
        comprobarIndice(index);
        Node<E> cursor = first;
        for (int i = 0; i < index; i++) cursor = cursor.getNext();
        return cursor.getInfo();
    }

    private void comprobarIndice(int index) {
        if (index < 0 || index >= size) {
            throw new UnsupportedOperationException("Índice fuera de rango.");
        }
    }

    // Permite recorrer la cola en O(n), sin repetir get(index) para cada nodo.
    Node<E> getFirst() { return first; }

    @Override public int size() { return size; }
    @Override public boolean isEmpty() { return size == 0; }
    @Override public void clear() { first = null; size = 0; }
}
