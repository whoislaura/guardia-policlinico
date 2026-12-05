package cu.policlinico.estructuras;

import cu.policlinico.modelo.EstadoLlegada;
import cu.policlinico.modelo.Llegada;
import cu.policlinico.modelo.NivelTriaje;
import cu.policlinico.modelo.Paciente;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ColaPrioridadTest {
    private static final LocalDateTime INICIO = LocalDateTime.of(2026, 11, 23, 8, 0);

    private Llegada llegada(long id, int minuto, NivelTriaje nivel, boolean embarazada) {
        return llegada(id, minuto, nivel, embarazada, LocalDate.of(2000, 1, 1));
    }

    private Llegada llegada(long id, int minuto, NivelTriaje nivel, boolean embarazada,
                            LocalDate nacimiento) {
        Paciente paciente = new Paciente(String.format("%011d", id), "Paciente " + id,
                nacimiento, "F", "Dirección de prueba", "55555555");
        return new Llegada(id, paciente, INICIO.plusMinutes(minuto), nivel,
                embarazada, EstadoLlegada.EN_ESPERA);
    }

    @Test
    void cp01EstructuraVacia() {
        ColaPrioridad cola = new ColaPrioridad();
        assertTrue(cola.estaVacia());
        assertEquals(0, cola.tamano());
        assertNull(cola.frente());
        assertNull(cola.extraer());
        assertNull(cola.buscarPorCI("00000000001"));
        assertEquals(0, cola.aArreglo().length);
    }

    @Test
    void cp02ReclasificarEnVaciaNoModificaNada() {
        ColaPrioridad cola = new ColaPrioridad();
        assertThrows(IllegalArgumentException.class,
                () -> cola.reclasificar("00000000001", NivelTriaje.ROJO));
        assertTrue(cola.estaVacia());
        assertEquals(0, cola.tamano());
    }

    @Test
    void cp03ReclasificarUnSoloElementoConservaIdentidadYHora() {
        ColaPrioridad cola = new ColaPrioridad();
        Llegada original = llegada(1, 0, NivelTriaje.VERDE, false);
        cola.insertar(original);
        cola.reclasificar(original.paciente().ci(), NivelTriaje.ROJO);
        assertEquals(1, cola.tamano());
        assertEquals(original.numero(), cola.frente().numero());
        assertSame(original.paciente(), cola.frente().paciente());
        assertEquals(original.fechaHora(), cola.frente().fechaHora());
        assertEquals(NivelTriaje.ROJO, cola.frente().nivel());
    }

    @Test
    void cp04ExtraerUnSoloElementoDejaColaVacia() {
        ColaPrioridad cola = new ColaPrioridad();
        Llegada unica = llegada(1, 0, NivelTriaje.VERDE, false);
        cola.insertar(unica);
        assertSame(unica, cola.frente());
        assertSame(unica, cola.extraer());
        assertNull(cola.frente());
        assertNull(cola.extraer());
        assertEquals(0, cola.tamano());
        assertTrue(cola.estaVacia());
    }

    @Test
    void cp05EjemploDelEnunciadoYReclasificacionDesdeElFinal() {
        ColaPrioridad cola = new ColaPrioridad();
        cola.insertar(llegada(1, 0, NivelTriaje.VERDE, false));
        cola.insertar(llegada(2, 5, NivelTriaje.VERDE, false));
        cola.insertar(llegada(3, 10, NivelTriaje.AMARILLO, false));
        cola.insertar(llegada(4, 15, NivelTriaje.AMARILLO, true));
        assertOrden(cola, 4, 3, 1, 2);
        cola.reclasificar("00000000002", NivelTriaje.ROJO);
        assertOrden(cola, 2, 4, 3, 1);
        assertEquals(4, cola.tamano());
    }

    @Test
    void cp06MismoNivelDescensoYNuloSonRechazadosSinAlterarOrden() {
        ColaPrioridad cola = new ColaPrioridad();
        cola.insertar(llegada(1, 0, NivelTriaje.AMARILLO, false));
        cola.insertar(llegada(2, 5, NivelTriaje.VERDE, false));
        assertThrows(IllegalArgumentException.class,
                () -> cola.reclasificar("00000000001", NivelTriaje.AMARILLO));
        assertThrows(IllegalArgumentException.class,
                () -> cola.reclasificar("00000000001", NivelTriaje.VERDE));
        assertThrows(IllegalArgumentException.class,
                () -> cola.reclasificar("00000000001", null));
        assertOrden(cola, 1, 2);
        assertEquals(NivelTriaje.AMARILLO, cola.frente().nivel());
    }

    @Test
    void cp08AusenteConColaNoVaciaNoAlteraElementos() {
        ColaPrioridad cola = new ColaPrioridad();
        cola.insertar(llegada(1, 0, NivelTriaje.VERDE, false));
        assertThrows(IllegalArgumentException.class,
                () -> cola.reclasificar("00000000999", NivelTriaje.ROJO));
        assertOrden(cola, 1);
    }

    @Test
    void cp15PreferentesCompartenFifoYNuncaSuperanUnNivelSuperior() {
        ColaPrioridad cola = new ColaPrioridad();
        cola.insertar(llegada(1, 0, NivelTriaje.AMARILLO, false));
        cola.insertar(llegada(2, 5, NivelTriaje.AMARILLO, false, LocalDate.of(1950, 11, 23)));
        cola.insertar(llegada(3, 10, NivelTriaje.AMARILLO, true));
        cola.insertar(llegada(4, 15, NivelTriaje.AMARILLO, true, LocalDate.of(1950, 11, 23)));
        cola.insertar(llegada(5, 30, NivelTriaje.ROJO, false));
        assertOrden(cola, 5, 2, 3, 4, 1);
    }

    @Test
    void cp16EmpateDeHoraSeResuelvePorNumeroInclusoSiSeInsertaEnOrdenInverso() {
        ColaPrioridad cola = new ColaPrioridad();
        cola.insertar(llegada(3, 0, NivelTriaje.VERDE, false));
        cola.insertar(llegada(1, 0, NivelTriaje.VERDE, false));
        cola.insertar(llegada(2, 0, NivelTriaje.VERDE, false));
        assertOrden(cola, 1, 2, 3);
    }

    @Test
    void cp17EdadCumplidaSeEvaluaAlLlegarYUmbralEs76() {
        Llegada cumple76 = llegada(1, 0, NivelTriaje.VERDE, false, LocalDate.of(1950, 11, 23));
        Llegada aun75 = llegada(2, 0, NivelTriaje.VERDE, false, LocalDate.of(1950, 11, 24));
        assertTrue(cumple76.esPreferente());
        assertFalse(aun75.esPreferente());
    }

    @Test
    void rechazaDuplicadoDePacienteIdYEstadoAjenoALaEspera() {
        ColaPrioridad cola = new ColaPrioridad();
        Llegada primera = llegada(1, 0, NivelTriaje.VERDE, false);
        cola.insertar(primera);
        assertThrows(IllegalArgumentException.class, () -> cola.insertar(primera));
        assertThrows(IllegalArgumentException.class, () -> cola.insertar(
                new Llegada(2, primera.paciente(), INICIO, NivelTriaje.ROJO, false, EstadoLlegada.EN_ESPERA)));
        assertThrows(IllegalArgumentException.class, () -> cola.insertar(
                new Llegada(3, llegada(3, 0, NivelTriaje.VERDE, false).paciente(), INICIO,
                        NivelTriaje.ROJO, false, EstadoLlegada.EN_ATENCION)));
        assertThrows(IllegalArgumentException.class, () -> cola.insertar(null));
        assertOrden(cola, 1);
    }

    @Test
    void reclasificarFrenteYMedioConservaFifoOriginalYNoCreaCiclos() {
        ColaPrioridad cola = new ColaPrioridad();
        cola.insertar(llegada(1, 10, NivelTriaje.AMARILLO, false));
        cola.insertar(llegada(2, 0, NivelTriaje.VERDE, false));
        cola.insertar(llegada(3, 20, NivelTriaje.VERDE, false));
        cola.reclasificar("00000000002", NivelTriaje.AMARILLO);
        assertOrden(cola, 2, 1, 3);
        cola.reclasificar("00000000002", NivelTriaje.ROJO);
        assertOrden(cola, 2, 1, 3);
        assertEquals(2, cola.extraer().numero());
        assertEquals(1, cola.extraer().numero());
        assertEquals(3, cola.extraer().numero());
        assertTrue(cola.estaVacia());
    }

    @Test
    void rechazaNumeroRepetidoAunqueSeaOtroPaciente() {
        ColaPrioridad cola = new ColaPrioridad();
        Llegada primera = llegada(1, 0, NivelTriaje.VERDE, false);
        cola.insertar(primera);
        Llegada repetida = new Llegada(1, llegada(2, 1, NivelTriaje.ROJO, false).paciente(),
                INICIO.plusMinutes(1), NivelTriaje.ROJO, false, EstadoLlegada.EN_ESPERA);
        assertThrows(IllegalArgumentException.class, () -> cola.insertar(repetida));
        assertOrden(cola, 1);
        assertSame(primera, cola.extraer());
    }

    @Test
    void modificarArregloDeConsultaNoCambiaLaCola() {
        ColaPrioridad cola = new ColaPrioridad();
        Llegada primera = llegada(1, 0, NivelTriaje.VERDE, false);
        cola.insertar(primera);
        Llegada[] consulta = cola.aArreglo();
        consulta[0] = null;
        assertSame(primera, cola.frente());
        assertOrden(cola, 1);
    }

    @Test
    void extraeTodosLosNivelesYPreferenciasSinPerderNodos() {
        ColaPrioridad cola = new ColaPrioridad();
        cola.insertar(llegada(1, 0, NivelTriaje.VERDE, false));
        cola.insertar(llegada(2, 1, NivelTriaje.AMARILLO, false));
        cola.insertar(llegada(3, 2, NivelTriaje.ROJO, false));
        cola.insertar(llegada(4, 3, NivelTriaje.VERDE, true));
        cola.insertar(llegada(5, 4, NivelTriaje.AMARILLO, true));
        cola.insertar(llegada(6, 5, NivelTriaje.ROJO, true));
        long[] esperado = {6, 3, 5, 2, 4, 1};
        for (int i = 0; i < esperado.length; i++) {
            assertEquals(esperado[i], cola.frente().numero());
            assertEquals(esperado[i], cola.extraer().numero());
            assertEquals(esperado.length - i - 1, cola.tamano());
        }
        assertTrue(cola.estaVacia());
        assertNull(cola.extraer());
    }

    private void assertOrden(ColaPrioridad cola, long... numeros) {
        Llegada[] llegadas = cola.aArreglo();
        assertEquals(numeros.length, llegadas.length);
        assertEquals(numeros.length, cola.tamano());
        for (int i = 0; i < numeros.length; i++) {
            assertEquals(numeros[i], llegadas[i].numero());
        }
    }
}
