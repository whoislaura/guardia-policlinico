package cu.policlinico.interfaz;

import cu.policlinico.datos.LlegadaJdbcDAO;
import cu.policlinico.datos.ReporteGuardia;
import cu.policlinico.datos.UsuarioJdbcDAO;
import cu.policlinico.modelo.Llegada;
import cu.policlinico.modelo.NivelTriaje;
import cu.policlinico.modelo.Paciente;
import cu.policlinico.servicio.OperacionConfirmadaException;
import cu.policlinico.servicio.ServicioAutenticacion;
import cu.policlinico.servicio.ServicioGuardia;
import cu.policlinico.servicio.Sesion;

import java.io.IOException;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.application.Application;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import javafx.util.converter.LocalDateStringConverter;
import org.postgresql.ds.PGSimpleDataSource;

public final class GuardiaFx extends Application {
    private static final String AZUL = "#16324D";
    private static final String FONDO = "#F4F7FA";
    private static final String ACENTO = "#176B9A";
    private static final String BLANCO = "#FFFFFF";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private final Clock reloj = Clock.system(ZoneId.of("America/Havana"));
    private final Timeline tiempos = new Timeline(new KeyFrame(javafx.util.Duration.seconds(1), event -> actualizarTiempos()));
    private Tarjeta[] tarjetas = new Tarjeta[0];
    private LocalDateTime horaApertura;
    private Map<Long, Integer> minutosEsperaDemo = Map.of();
    private Stage ventana;
    private Vista principal;
    private Sesion sesion;
    private ServicioGuardia servicio;

    public static void main(String[] args) {
        Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("es-CU"));
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        horaApertura = LocalDateTime.now(reloj);
        ventana = stage;
        ventana.setTitle("Guardia del policlínico");
        ventana.setMinWidth(960);
        ventana.setMinHeight(680);
        tiempos.setCycleCount(Timeline.INDEFINITE);
        abrirAcceso();
        ventana.show();
    }

    @Override public void stop() {
        tiempos.stop();
        cerrarSesion();
    }

    private void cerrarSesion() {
        if (sesion != null) sesion.close();
        sesion = null;
        servicio = null;
    }

    private PGSimpleDataSource configurarConexion() {
        String url = System.getenv("PG_URL");
        String usuario = System.getenv("PG_USUARIO");
        if (url == null || !url.startsWith("jdbc:postgresql:") || usuario == null || usuario.isBlank()) {
            throw new IllegalStateException("Configura PG_URL y PG_USUARIO para conectar con PostgreSQL.");
        }
        PGSimpleDataSource fuente = new PGSimpleDataSource();
        try {
            fuente.setURL(url);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("Revisa la dirección de PostgreSQL en PG_URL.", ex);
        }
        fuente.setUser(usuario);
        fuente.setPassword(System.getenv("PG_CLAVE"));
        fuente.setConnectTimeout(4);
        fuente.setSocketTimeout(8);
        fuente.setOptions("-c statement_timeout=5000 -c lock_timeout=4000");
        return fuente;
    }

    private void abrirAcceso() {
        tiempos.stop();
        tarjetas = new Tarjeta[0];
        principal = null;
        cerrarSesion();
        Vista vista = new Vista("acceso");
        fondo(vista.raiz, FONDO, 0);
        fondo(vista.region("tarjeta"), BLANCO, 14);
        accion(vista.boton("entrar"), ACENTO, BLANCO, () -> {
            String usuario = vista.texto("usuario").getText().trim();
            char[] clave = vista.texto("clave").getText().toCharArray();
            try {
                if (usuario.isEmpty() || usuario.length() > 60) {
                    vista.texto("usuario").requestFocus();
                    throw new IllegalArgumentException("Indica un usuario de hasta 60 caracteres.");
                }
                if (clave.length == 0) {
                    vista.texto("clave").requestFocus();
                    throw new IllegalArgumentException("Introduce la contraseña.");
                }
                vista.texto("clave").clear();
                PGSimpleDataSource fuente = configurarConexion();
                sesion = new ServicioAutenticacion(new UsuarioJdbcDAO(fuente)).autenticar(usuario, clave);
                LlegadaJdbcDAO llegadas = new LlegadaJdbcDAO(fuente);
                minutosEsperaDemo = llegadas.cargarMinutosEsperaDemo();
                servicio = new ServicioGuardia(llegadas, sesion, reloj);
                abrirPrincipal();
            } catch (SQLException ex) {
                cerrarSesion();
                aviso(vista, "No se pudieron cargar los tiempos de la sala. Compruebe la conexión.", true);
            } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
                cerrarSesion();
                aviso(vista, ex.getMessage(), true);
                vista.texto(usuario.isEmpty() || usuario.length() > 60 ? "usuario" : "clave").requestFocus();
            } finally {
                java.util.Arrays.fill(clave, '\0');
            }
        });
        if (ventana.getScene() == null) ventana.setScene(new Scene(vista.raiz, 1140, 760));
        else ventana.getScene().setRoot(vista.raiz);
    }

    private void abrirPrincipal() {
        principal = new Vista("principal");
        fondo(principal.raiz, FONDO, 0);
        fondo(principal.region("menu"), AZUL, 0);
        principal.etiqueta("rol").setText(switch (sesion.rol()) {
            case "ENFERMERA" -> "Enfermería de triaje";
            case "MEDICO" -> "Médico de guardia";
            default -> "Dirección";
        });
        principal.etiqueta("usuarioActivo").setText(sesion.nombre());
        mostrar(principal.boton("espera"), !"DIRECTOR".equals(sesion.rol()));
        mostrar(principal.boton("registrar"), "ENFERMERA".equals(sesion.rol()));
        mostrar(principal.boton("atender"), "MEDICO".equals(sesion.rol()));
        mostrar(principal.boton("reportes"), "DIRECTOR".equals(sesion.rol()));
        accion(principal.boton("espera"), AZUL, BLANCO, this::abrirEspera);
        accion(principal.boton("registrar"), AZUL, BLANCO, this::abrirRegistro);
        accion(principal.boton("atender"), AZUL, BLANCO, this::abrirAtencion);
        accion(principal.boton("reportes"), AZUL, BLANCO, this::abrirReportes);
        accion(principal.boton("salir"), AZUL, BLANCO, this::abrirAcceso);
        ventana.getScene().setRoot(principal.raiz);
        if ("DIRECTOR".equals(sesion.rol())) abrirReportes();
        else abrirEspera();
    }

    private void poner(String seleccionado, Vista vista) {
        tiempos.stop();
        tarjetas = new Tarjeta[0];
        ((StackPane) principal.region("contenido")).getChildren().setAll(vista.raiz);
        for (String id : new String[]{"espera", "registrar", "atender", "reportes"}) {
            fondo(principal.boton(id), id.equals(seleccionado) ? ACENTO : AZUL, 7);
        }
    }

    private void abrirEspera() {
        Vista vista = new Vista("espera");
        poner("espera", vista);
        boolean enfermeria = "ENFERMERA".equals(sesion.rol());
        mostrar(vista.region("detalle"), enfermeria);
        mostrar(vista.boton("llamar"), !enfermeria);
        fondo(vista.region("detalle"), BLANCO, 10);
        fondo(vista.region("lista"), FONDO, 8);
        accion(vista.boton("llamar"), ACENTO, BLANCO, () -> llamar(vista));
        accion(vista.boton("actualizar"), "#E4EDF4", AZUL, () -> {
            try {
                servicio.reconstruirEspera();
                mostrarEspera(vista);
            } catch (IllegalStateException ex) {
                bloquearEspera(vista);
                aviso(vista, ex.getMessage(), true);
            }
        });
        mostrarEspera(vista);
        tiempos.play();
    }

    private void mostrarEspera(Vista vista) {
        try {
            Llegada[] llegadas = servicio.consultarEspera();
            vista.region("detalle").setDisable(false);
            dibujarCola(vista, llegadas, 0, 0);
            if ("MEDICO".equals(sesion.rol())) {
                vista.boton("llamar").setDisable(llegadas.length == 0 || servicio.consultarAtencionesAbiertas().length > 0);
            }
            aviso(vista, "", false);
        } catch (IllegalStateException ex) {
            bloquearEspera(vista);
            aviso(vista, ex.getMessage(), true);
        }
    }

    private static void bloquearEspera(Vista vista) {
        vista.boton("llamar").setDisable(true);
        vista.region("detalle").setDisable(true);
    }

    private void dibujarCola(Vista vista, Llegada[] llegadas, long animar, double origen) {
        VBox lista = (VBox) vista.region("lista");
        lista.getChildren().clear();
        tarjetas = new Tarjeta[llegadas.length];
        vista.etiqueta("total").setText(llegadas.length + " llegadas en espera");
        vista.etiqueta("seleccion").setText("Selecciona una llegada.");
        vista.etiqueta("error").setText("");
        vista.eleccion("nivel").getItems().clear();
        vista.eleccion("nivel").setDisable(true);
        vista.texto("motivo").clear();
        vista.texto("motivo").setDisable(true);
        vista.boton("guardar").setDisable(true);
        int pos = 0;
        for (NivelTriaje nivel : NivelTriaje.values()) {
            long cantidad = java.util.Arrays.stream(llegadas).filter(llegada -> llegada.nivel() == nivel).count();
            Label seccion = new Label(nombre(nivel) + "  ·  " + cantidad);
            seccion.setFont(Font.font("Segoe UI Bold", 15));
            seccion.setTextFill(Color.web(AZUL));
            lista.getChildren().add(seccion);
            if (cantidad == 0) lista.getChildren().add(new Label("Sin llegadas"));
            for (Llegada llegada : llegadas) {
                if (llegada.nivel() != nivel) continue;
                Vista nodo = new Vista("nodo");
                pintarNodo(nodo, llegada);
                Label tiempo = nodo.etiqueta("tiempo");
                Integer minutosDemo = minutosEsperaDemo.get(llegada.numero());
                LocalDateTime inicio = minutosDemo == null ? llegada.fechaHora() : horaApertura.minusMinutes(minutosDemo);
                tarjetas[pos++] = new Tarjeta(llegada.nivel(), inicio, tiempo, nodo.etiqueta("alerta"));
                if ("ENFERMERA".equals(sesion.rol())) {
                    Button tarjeta = new Button();
                    tarjeta.setGraphic(nodo.raiz);
                    tarjeta.setMaxWidth(Double.MAX_VALUE);
                    tarjeta.setPadding(Insets.EMPTY);
                    nodo.raiz.prefWidthProperty().bind(tarjeta.widthProperty().subtract(2));
                    tarjeta.setAccessibleText("Reclasificar llegada " + llegada.numero() + " " + llegada.paciente().nombre());
                    accion(tarjeta, color(nivel), AZUL, () -> seleccionar(vista, llegada, tarjeta));
                    lista.getChildren().add(tarjeta);
                    if (llegada.numero() == animar) desplazar(lista, tarjeta, origen);
                } else {
                    lista.getChildren().add(nodo.raiz);
                }
            }
        }
        actualizarTiempos();
    }

    private void pintarNodo(Vista nodo, Llegada llegada) {
        fondo(nodo.raiz, color(llegada.nivel()), 9);
        nodo.etiqueta("numero").setText("#" + llegada.numero());
        nodo.etiqueta("nombre").setText(llegada.paciente().nombre());
        nodo.etiqueta("etiquetaNivel").setText(nombre(llegada.nivel()));
        Label edad = new Label("75+");
        edad.setFont(Font.font("Segoe UI Bold", 11));
        edad.setTextFill(Color.web(AZUL));
        nodo.etiqueta("mayor").setGraphic(edad);
        mostrar(nodo.etiqueta("embarazo"), llegada.embarazada());
        mostrar(nodo.etiqueta("mayor"), llegada.paciente().edadEn(llegada.fechaHora().toLocalDate()) > 75);
    }

    private void seleccionar(Vista vista, Llegada llegada, Button tarjeta) {
        vista.etiqueta("seleccion").setText("#" + llegada.numero() + " · " + llegada.paciente().nombre());
        ChoiceBox<String> nivel = vista.eleccion("nivel");
        nivel.getItems().clear();
        for (NivelTriaje opcion : NivelTriaje.values()) {
            if (opcion.orden() < llegada.nivel().orden()) nivel.getItems().add(nombre(opcion));
        }
        nivel.getSelectionModel().selectFirst();
        nivel.setDisable(nivel.getItems().isEmpty());
        vista.texto("motivo").clear();
        vista.texto("motivo").setDisable(nivel.getItems().isEmpty());
        vista.etiqueta("error").setText(nivel.getItems().isEmpty() ? "Esta llegada ya tiene la prioridad máxima." : "");
        accion(vista.boton("guardar"), ACENTO, BLANCO, () -> {
            String motivo = vista.texto("motivo").getText().trim();
            if (nivel.getValue() == null || motivo.isEmpty() || motivo.length() > 200) {
                vista.etiqueta("error").setText("Selecciona un nivel superior e indica un motivo de hasta 200 caracteres.");
                if (nivel.getValue() == null) nivel.requestFocus();
                else vista.texto("motivo").requestFocus();
                return;
            }
            double origen = tarjeta.getLayoutY();
            try {
                servicio.reclasificar(llegada.paciente().ci(), nivel(nivel.getValue()), motivo);
                dibujarCola(vista, servicio.consultarEspera(), llegada.numero(), origen);
                aviso(vista, "Llegada #" + llegada.numero() + " reclasificada.", false);
            } catch (OperacionConfirmadaException ex) {
                bloquearEspera(vista);
                aviso(vista, ex.getMessage(), true);
            } catch (IllegalStateException ex) {
                bloquearEspera(vista);
                aviso(vista, ex.getMessage() + " Pulsa Actualizar.", true);
            } catch (IllegalArgumentException ex) {
                vista.etiqueta("error").setText(ex.getMessage());
            }
        });
        vista.boton("guardar").setDisable(nivel.getItems().isEmpty());
    }

    private void desplazar(VBox lista, Button tarjeta, double origen) {
        javafx.application.Platform.runLater(() -> {
            if (lista.getScene() == null) return;
            lista.applyCss();
            lista.layout();
            // Se conserva el orden del VBox, modificando solo el orden de pintura.
            tarjeta.setViewOrder(-1);
            tarjeta.setTranslateY(origen - tarjeta.getLayoutY());
            TranslateTransition transicion = new TranslateTransition(javafx.util.Duration.millis(270), tarjeta);
            transicion.setToY(0);
            transicion.setOnFinished(event -> tarjeta.setViewOrder(0));
            transicion.play();
        });
    }

    private void actualizarTiempos() {
        LocalDateTime ahora = LocalDateTime.now(reloj);
        for (Tarjeta tarjeta : tarjetas) {
            Duration espera = Duration.between(tarjeta.inicioEspera(), ahora);
            long segundos = Math.max(0, espera.toSeconds());
            tarjeta.tiempo.setText("%02d:%02d:%02d".formatted(segundos / 3600, segundos / 60 % 60, segundos % 60));
            mostrar(tarjeta.alerta, tarjeta.nivel().requiereAlerta(espera));
        }
    }

    private void abrirRegistro() {
        Vista vista = new Vista("registro");
        poner("registrar", vista);
        fondo(vista.region("tarjeta"), BLANCO, 10);
        vista.eleccion("sexo").getItems().setAll("F", "M", "X");
        vista.eleccion("nivel").getItems().setAll("Rojo", "Amarillo", "Verde");
        String[] ciPrecargado = {null};
        accion(vista.boton("buscar"), "#E4EDF4", AZUL, () -> {
            try {
                String ci = carné(vista);
                Paciente paciente = servicio.buscarPaciente(ci);
                if (paciente == null) {
                    if (ciPrecargado[0] != null && !ci.equals(ciPrecargado[0])) limpiarFicha(vista);
                    ciPrecargado[0] = null;
                    aviso(vista, "Carné sin ficha. Completa los datos del paciente.", false);
                    vista.texto("nombre").requestFocus();
                    return;
                }
                ciPrecargado[0] = paciente.ci();
                vista.texto("nombre").setText(paciente.nombre());
                vista.fecha("nacimiento").setValue(paciente.fechaNacimiento());
                vista.eleccion("sexo").setValue(paciente.sexo());
                vista.texto("direccion").setText(paciente.direccion());
                vista.texto("telefono").setText(paciente.telefono());
                aviso(vista, "Ficha precargada.", false);
            } catch (IllegalArgumentException | IllegalStateException ex) {
                aviso(vista, ex.getMessage(), true);
            }
        });
        vista.boton("guardar").setDisable(!servicio.estaSincronizada());
        if (!servicio.estaSincronizada()) aviso(vista, "Actualiza la sala de espera antes de registrar.", true);
        accion(vista.boton("guardar"), ACENTO, BLANCO, () -> {
            try {
                String ci = carné(vista);
                if (ciPrecargado[0] != null && !ci.equals(ciPrecargado[0])) {
                    vista.texto("ci").requestFocus();
                    throw new IllegalArgumentException("El carné cambió. Pulsa Buscar para comprobar la ficha correcta.");
                }
                String nombre = textoObligatorio(vista, "nombre", 100, "Indica un nombre de hasta 100 caracteres.");
                try {
                    Paciente.validarNombre(nombre);
                } catch (IllegalArgumentException ex) {
                    vista.texto("nombre").requestFocus();
                    throw ex;
                }
                LocalDate nacimiento = leerFecha(vista.fecha("nacimiento"));
                if (nacimiento.isAfter(LocalDate.now(reloj))) {
                    vista.fecha("nacimiento").requestFocus();
                    throw new IllegalArgumentException("El nacimiento no puede ser posterior a hoy.");
                }
                String sexo = seleccionar(vista, "sexo", "Selecciona el sexo.");
                try {
                    Paciente.validarSexo(sexo);
                } catch (IllegalArgumentException ex) {
                    vista.eleccion("sexo").requestFocus();
                    throw ex;
                }
                String telefono = textoObligatorio(vista, "telefono", 20, "Indica un teléfono de hasta 20 caracteres.");
                try {
                    Paciente.validarTelefono(telefono);
                } catch (IllegalArgumentException ex) {
                    vista.texto("telefono").requestFocus();
                    throw ex;
                }
                String direccion = textoObligatorio(vista, "direccion", Integer.MAX_VALUE, "Indica la dirección.");
                NivelTriaje nivel = nivel(seleccionar(vista, "nivel", "Selecciona el nivel de triaje."));
                String motivo = textoObligatorio(vista, "motivo", 300, "Indica un motivo de hasta 300 caracteres.");
                Paciente paciente = new Paciente(ci, nombre, nacimiento, sexo, direccion, telefono);
                boolean embarazo = ((CheckBox) vista.objeto("embarazada")).isSelected();
                Llegada registrada = servicio.registrarLlegada(paciente, motivo, nivel, embarazo);
                ciPrecargado[0] = null;
                limpiarRegistro(vista);
                aviso(vista, "Llegada #" + registrada.numero() + " registrada.", false);
                vista.texto("ci").requestFocus();
            } catch (OperacionConfirmadaException ex) {
                ciPrecargado[0] = null;
                limpiarRegistro(vista);
                vista.boton("guardar").setDisable(true);
                aviso(vista, ex.getMessage(), true);
            } catch (IllegalArgumentException | IllegalStateException ex) {
                aviso(vista, ex.getMessage(), true);
                vista.boton("guardar").setDisable(!servicio.estaSincronizada());
            }
        });
    }

    private static void limpiarFicha(Vista vista) {
        for (String id : new String[]{"nombre", "direccion", "telefono"}) vista.texto(id).clear();
        vista.fecha("nacimiento").setValue(null);
        vista.eleccion("sexo").getSelectionModel().clearSelection();
    }

    private static void limpiarRegistro(Vista vista) {
        limpiarFicha(vista);
        vista.texto("ci").clear();
        vista.texto("motivo").clear();
        vista.eleccion("nivel").getSelectionModel().clearSelection();
        ((CheckBox) vista.objeto("embarazada")).setSelected(false);
    }

    private void llamar(Vista vista) {
        try {
            Llegada llegada = servicio.llamarSiguiente();
            if (llegada == null) {
                if ("esperaVista".equals(vista.raiz.getId())) mostrarEspera(vista);
                vista.boton("llamar").setDisable(true);
                aviso(vista, "No hay pacientes en espera.", false);
                return;
            }
            abrirAtencion("Llegada #" + llegada.numero() + " en atención.", false);
        } catch (OperacionConfirmadaException ex) {
            abrirAtencion(ex.getMessage(), true);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            aviso(vista, ex.getMessage(), true);
            vista.boton("llamar").setDisable(!servicio.estaSincronizada());
        }
    }

    private void abrirAtencion() { abrirAtencion("", false); }

    private void abrirAtencion(String mensaje, boolean error) {
        Vista vista = new Vista("atencion");
        poner("atender", vista);
        fondo(vista.region("tarjeta"), BLANCO, 10);
        ChoiceBox<Llegada> abiertas = vista.eleccion("abiertas");
        mostrar(abiertas, false);
        mostrar(vista.region("formulario"), false);
        vista.boton("llamar").setDisable(true);
        vista.etiqueta("paciente").setText("Sin atención abierta");
        aviso(vista, mensaje, error);
        accion(vista.boton("llamar"), ACENTO, BLANCO, () -> llamar(vista));
        Llegada[] atenciones;
        try {
            atenciones = servicio.consultarAtencionesAbiertas();
        } catch (IllegalStateException ex) {
            vista.etiqueta("paciente").setText("Atenciones no disponibles");
            aviso(vista, combinar(mensaje, ex.getMessage()), true);
            return;
        }
        boolean sincronizada = servicio.estaSincronizada();
        if (!sincronizada && mensaje.isEmpty()) {
            aviso(vista, "Actualiza la sala de espera antes de continuar.", true);
        }
        vista.boton("llamar").setDisable(!sincronizada || atenciones.length != 0 || servicio.consultarEspera().length == 0);
        if (atenciones.length == 0) return;
        mostrar(vista.region("formulario"), true);
        mostrar(abiertas, atenciones.length > 1);
        abiertas.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(Llegada llegada) { return identificar(llegada); }
            @Override public Llegada fromString(String texto) { throw new UnsupportedOperationException(); }
        });
        abiertas.getItems().setAll(atenciones);
        abiertas.getSelectionModel().selectFirst();
        vista.etiqueta("paciente").setText(identificar(abiertas.getValue()));
        ChoiceBox<String> destinos = vista.eleccion("destino");
        destinos.getItems().setAll("Alta", "Remisión al hospital", "Ingreso en observación");
        mostrar(vista.region("remision"), false);
        destinos.valueProperty().addListener((obs, anterior, valor) ->
                mostrar(vista.region("remision"), "Remisión al hospital".equals(valor)));
        @SuppressWarnings("unchecked")
        ComboBox<String> diagnostico = (ComboBox<String>) vista.objeto("diagnostico");
        try {
            diagnostico.getItems().setAll(servicio.consultarDiagnosticos());
        } catch (IllegalStateException ex) {
            aviso(vista, combinar(mensaje, ex.getMessage()), true);
        }
        boolean[] restaurando = {false};
        abiertas.valueProperty().addListener((obs, anterior, nueva) -> {
            if (restaurando[0] || nueva == null) return;
            boolean cambios = !diagnostico.getEditor().getText().isBlank()
                    || !vista.texto("tratamiento").getText().isBlank()
                    || destinos.getValue() != null || !vista.texto("presuntivo").getText().isBlank();
            if (cambios && !confirmarDescarte()) {
                restaurando[0] = true;
                abiertas.setValue(anterior);
                restaurando[0] = false;
                return;
            }
            diagnostico.setValue(null);
            diagnostico.getEditor().clear();
            vista.texto("tratamiento").clear();
            destinos.setValue(null);
            vista.texto("presuntivo").clear();
            vista.etiqueta("paciente").setText(identificar(nueva));
        });
        vista.boton("finalizar").setDisable(!sincronizada);
        accion(vista.boton("finalizar"), ACENTO, BLANCO, () -> {
            try {
                String nombre = diagnostico.getEditor().getText().trim();
                if (nombre.isEmpty() || nombre.length() > 120) {
                    diagnostico.getEditor().requestFocus();
                    throw new IllegalArgumentException("Indica un diagnóstico de hasta 120 caracteres.");
                }
                String tratamiento = textoObligatorio(vista, "tratamiento", 500,
                        "Indica un tratamiento de hasta 500 caracteres.");
                String destino = switch (seleccionar(vista, "destino", "Selecciona el destino.")) {
                    case "Alta" -> "ALTA";
                    case "Remisión al hospital" -> "REMISION";
                    case "Ingreso en observación" -> "OBSERVACION";
                    default -> throw new IllegalArgumentException("Selecciona el destino.");
                };
                String presuntivo = "REMISION".equals(destino)
                        ? textoObligatorio(vista, "presuntivo", 300, "Indica un diagnóstico presuntivo de hasta 300 caracteres.")
                        : null;
                long numero = abiertas.getValue().numero();
                servicio.finalizarAtencion(numero, nombre, tratamiento, destino, presuntivo);
                abrirAtencion("Atención #" + numero + " finalizada.", false);
            } catch (OperacionConfirmadaException ex) {
                abrirAtencion(ex.getMessage(), true);
            } catch (IllegalArgumentException | IllegalStateException ex) {
                aviso(vista, ex.getMessage(), true);
                vista.boton("finalizar").setDisable(!servicio.estaSincronizada());
            }
        });
    }

    private static String identificar(Llegada llegada) {
        return llegada == null ? "" : "#" + llegada.numero() + " · " + llegada.paciente().nombre();
    }

    private boolean confirmarDescarte() {
        ButtonType descartar = new ButtonType("Descartar cambios", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelar = new ButtonType("Seguir editando", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert dialogo = new Alert(Alert.AlertType.CONFIRMATION,
                "Hay datos sin guardar en la atención actual.", cancelar, descartar);
        dialogo.initOwner(ventana);
        dialogo.setTitle("Cambiar de atención");
        dialogo.setHeaderText("¿Descartar los cambios?");
        return dialogo.showAndWait().orElse(cancelar) == descartar;
    }

    private static String combinar(String primero, String segundo) {
        return primero.isBlank() ? segundo : primero + " " + segundo;
    }

    private void abrirReportes() {
        Vista vista = new Vista("reportes");
        poner("reportes", vista);
        LocalDate dia = LocalDateTime.now(reloj).minusHours(7).toLocalDate();
        vista.fecha("fecha").setValue(dia);
        vista.fecha("fecha").getEditor().setText(dia.format(FECHA));
        ChoiceBox<ReporteGuardia> tipo = vista.eleccion("tipo");
        tipo.getItems().setAll(ReporteGuardia.values());
        tipo.getSelectionModel().selectFirst();
        accion(vista.boton("consultar"), ACENTO, BLANCO, () -> cargarReporte(vista));
        cargarReporte(vista);
    }

    private void cargarReporte(Vista vista) {
        @SuppressWarnings("unchecked")
        TableView<String[]> tabla = (TableView<String[]>) vista.objeto("tabla");
        tabla.getColumns().clear();
        tabla.getItems().clear();
        tabla.setPlaceholder(new Label("Sin datos para esta guardia"));
        try {
            LocalDate fecha = leerFecha(vista.fecha("fecha"));
            ChoiceBox<ReporteGuardia> tipo = vista.eleccion("tipo");
            ReporteGuardia reporte = tipo.getValue();
            if (reporte == null) {
                tipo.requestFocus();
                throw new IllegalArgumentException("Selecciona un reporte.");
            }
            String[][] filas = servicio.consultarReporte(reporte, fecha);
            vista.etiqueta("periodo").setTextFill(Color.web("#486581"));
            vista.etiqueta("periodo").setText(fecha.format(FECHA) + " 07:00 → "
                    + fecha.plusDays(1).format(FECHA) + " 07:00");
            String[] columnas = reporte.columnas();
            for (int i = 0; i < columnas.length; i++) {
                int columna = i;
                TableColumn<String[], String> encabezado = new TableColumn<>(columnas[i]);
                encabezado.setCellValueFactory(celda -> new ReadOnlyStringWrapper(celda.getValue()[columna]));
                encabezado.setSortable(false);
                tabla.getColumns().add(encabezado);
            }
            tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
            tabla.getItems().setAll(filas);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            vista.etiqueta("periodo").setTextFill(Color.web("#9C2E38"));
            vista.etiqueta("periodo").setText(ex.getMessage());
            tabla.setPlaceholder(new Label("Reporte no disponible"));
        }
    }

    private static String carné(Vista vista) {
        String ci = vista.texto("ci").getText().trim();
        if (!ci.matches("[0-9]{11}")) {
            vista.texto("ci").requestFocus();
            throw new IllegalArgumentException("El carné debe contener 11 dígitos.");
        }
        return ci;
    }

    private static String textoObligatorio(Vista vista, String id, int maximo, String mensaje) {
        TextInputControl control = vista.texto(id);
        String texto = control.getText().trim();
        if (texto.isEmpty() || texto.length() > maximo) {
            control.requestFocus();
            throw new IllegalArgumentException(mensaje);
        }
        return texto;
    }

    private static String seleccionar(Vista vista, String id, String mensaje) {
        ChoiceBox<String> control = vista.eleccion(id);
        if (control.getValue() == null) {
            control.requestFocus();
            throw new IllegalArgumentException(mensaje);
        }
        return control.getValue();
    }

    private static LocalDate leerFecha(DatePicker selector) {
        try {
            return LocalDate.parse(selector.getEditor().getText().trim(), FECHA);
        } catch (java.time.format.DateTimeParseException ex) {
            selector.getEditor().requestFocus();
            throw new IllegalArgumentException("Introduce una fecha válida en formato DD/MM/AAAA.", ex);
        }
    }

    private static String color(NivelTriaje nivel) {
        return switch (nivel) {
            case ROJO -> "#FCE8E8";
            case AMARILLO -> "#FFF3CE";
            case VERDE -> "#E5F4E9";
        };
    }

    private static NivelTriaje nivel(String nombre) {
        if (nombre == null) throw new IllegalArgumentException("Selecciona un nivel de triaje.");
        return NivelTriaje.valueOf(nombre.toUpperCase(java.util.Locale.ROOT));
    }

    private static String nombre(NivelTriaje nivel) {
        return switch (nivel) {
            case ROJO -> "Rojo";
            case AMARILLO -> "Amarillo";
            case VERDE -> "Verde";
        };
    }

    private static void mostrar(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }

    private static void aviso(Vista vista, String mensaje, boolean error) {
        Label etiqueta = vista.etiqueta("aviso");
        etiqueta.setTextFill(Color.web(error ? "#9C2E38" : AZUL));
        etiqueta.setText(mensaje);
    }

    private static void accion(Button boton, String color, String tinta, Runnable alPulsar) {
        fondo(boton, color, 7);
        boton.setTextFill(Color.web(tinta));
        boton.setOnAction(event -> alPulsar.run());
        if (!boton.getProperties().containsKey("foco")) {
            boton.getProperties().put("foco", true);
            boton.focusedProperty().addListener((obs, anterior, foco) -> boton.setBorder(foco
                    ? new Border(new BorderStroke(Color.web("#5EA9DE"), BorderStrokeStyle.SOLID,
                            new CornerRadii(7), new BorderWidths(2), new Insets(-2)))
                    : Border.EMPTY));
        }
    }

    private static void fondo(Region region, String color, double radio) {
        region.setBackground(new Background(new BackgroundFill(Color.web(color), new CornerRadii(radio), Insets.EMPTY)));
    }

    private record Tarjeta(NivelTriaje nivel, LocalDateTime inicioEspera, Label tiempo, Label alerta) { }

    private static final class Vista {
        final FXMLLoader loader;
        final Region raiz;

        Vista(String nombre) {
            loader = new FXMLLoader(Objects.requireNonNull(getClass().getResource("/vistas/" + nombre + ".fxml")));
            try {
                raiz = loader.load();
                for (Object valor : loader.getNamespace().values()) {
                    if (valor instanceof DatePicker selector) {
                        selector.setConverter(new LocalDateStringConverter(FECHA, FECHA));
                    }
                }
            } catch (IOException ex) {
                throw new IllegalStateException("No se pudo cargar la vista " + nombre, ex);
            }
        }

        Object objeto(String id) { return loader.getNamespace().get(id); }
        Region region(String id) { return (Region) objeto(id); }
        Button boton(String id) { return (Button) objeto(id); }
        Label etiqueta(String id) { return (Label) objeto(id); }
        TextInputControl texto(String id) { return (TextInputControl) objeto(id); }
        DatePicker fecha(String id) { return (DatePicker) objeto(id); }
        @SuppressWarnings("unchecked")
        <T> ChoiceBox<T> eleccion(String id) { return (ChoiceBox<T>) objeto(id); }
    }
}
