import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;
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

public final class GuardiaFxPreview extends Application {
    private static final String AZUL = "#16324D";
    private static final String FONDO = "#F4F7FA";
    private static final String ACENTO = "#176B9A";
    private static final String BLANCO = "#FFFFFF";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final String[] REPORTES = {"Llegadas por nivel", "Atenciones por diagnóstico",
            "Atenciones por destino", "Llegadas por estado", "Tiempos de espera",
            "Destinos por nivel", "Diagnósticos por nivel"};

    // shortcut: datos de demostración en memoria hasta aprobar las vistas e integrar los servicios.
    private final Clock reloj = Clock.system(ZoneId.of("America/Havana"));
    private final ColaPrioridad cola = new ColaPrioridad();
    private final Paciente fichaDemo = new Paciente("00000000015", "Nora Calvo",
            LocalDate.of(1991, 5, 8), "F", "Calle de ejemplo", "5550000");
    private final Timeline tiempos = new Timeline(new KeyFrame(javafx.util.Duration.seconds(1), event -> actualizarTiempos()));
    private Tarjeta[] tarjetas = new Tarjeta[0];
    private Stage ventana;
    private Vista principal;
    private String rol;
    private Llegada atencion;
    private long secuencia = 7;

    public static void main(String[] args) {
        Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("es-CU"));
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        ventana = stage;
        ventana.setTitle("Guardia del policlínico");
        ventana.setMinWidth(960);
        ventana.setMinHeight(680);
        sembrarCola();
        tiempos.setCycleCount(Timeline.INDEFINITE);
        abrirAcceso();
        ventana.show();
    }

    @Override public void stop() { tiempos.stop(); }

    private void sembrarCola() {
        agregar(1, "Ana Pérez", 39, NivelTriaje.ROJO, false, 8);
        agregar(2, "Elena Torres", 29, NivelTriaje.AMARILLO, true, 14);
        agregar(3, "Rafael Díaz", 78, NivelTriaje.AMARILLO, false, 43);
        agregar(4, "Daniel Ruiz", 31, NivelTriaje.AMARILLO, false, 48);
        agregar(5, "Isabel Mora", 83, NivelTriaje.VERDE, false, 132);
        agregar(6, "David Ortega", 26, NivelTriaje.VERDE, false, 36);
    }

    private void agregar(long numero, String nombre, int edad, NivelTriaje nivel, boolean embarazo, int minutos) {
        LocalDateTime ahora = LocalDateTime.now(reloj);
        Paciente paciente = new Paciente("%011d".formatted(numero), nombre,
                ahora.toLocalDate().minusYears(edad).minusMonths(1), "X", "Dirección ficticia", "5550000");
        cola.insertar(new Llegada(numero, paciente, ahora.minusMinutes(minutos), nivel, embarazo, EstadoLlegada.EN_ESPERA));
    }

    private void abrirAcceso() {
        tiempos.stop();
        tarjetas = new Tarjeta[0];
        principal = null;
        rol = null;
        Vista vista = new Vista("acceso");
        fondo(vista.raiz, FONDO, 0);
        fondo(vista.region("tarjeta"), BLANCO, 14);
        accion(vista.boton("entrar"), ACENTO, BLANCO, () -> {
            String usuario = vista.texto("usuario").getText().trim();
            if (!"demo".equals(vista.texto("clave").getText())
                    || !("enfermeria".equals(usuario) || "medico".equals(usuario) || "direccion".equals(usuario))) {
                vista.etiqueta("aviso").setText("Introduce una cuenta de prueba y la clave demo.");
                vista.texto("clave").requestFocus();
                return;
            }
            vista.texto("clave").clear();
            abrirPrincipal(usuario);
        });
        if (ventana.getScene() == null) ventana.setScene(new Scene(vista.raiz, 1140, 760));
        else ventana.getScene().setRoot(vista.raiz);
    }

    private void abrirPrincipal(String usuario) {
        rol = usuario;
        principal = new Vista("principal");
        fondo(principal.raiz, FONDO, 0);
        fondo(principal.region("menu"), AZUL, 0);
        principal.etiqueta("rol").setText(switch (rol) {
            case "enfermeria" -> "Enfermería de triaje";
            case "medico" -> "Médico de guardia";
            default -> "Dirección";
        });
        mostrar(principal.boton("espera"), !"direccion".equals(rol));
        mostrar(principal.boton("registrar"), "enfermeria".equals(rol));
        mostrar(principal.boton("atender"), "medico".equals(rol));
        mostrar(principal.boton("reportes"), "direccion".equals(rol));
        accion(principal.boton("espera"), AZUL, BLANCO, this::abrirEspera);
        accion(principal.boton("registrar"), AZUL, BLANCO, this::abrirRegistro);
        accion(principal.boton("atender"), AZUL, BLANCO, this::abrirAtencion);
        accion(principal.boton("reportes"), AZUL, BLANCO, this::abrirReportes);
        accion(principal.boton("salir"), AZUL, BLANCO, this::abrirAcceso);
        ventana.getScene().setRoot(principal.raiz);
        if ("direccion".equals(rol)) abrirReportes();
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
        boolean enfermeria = "enfermeria".equals(rol);
        mostrar(vista.region("detalle"), enfermeria);
        mostrar(vista.boton("llamar"), !enfermeria);
        fondo(vista.region("detalle"), BLANCO, 10);
        fondo(vista.region("lista"), FONDO, 8);
        vista.boton("llamar").setDisable(atencion != null || cola.estaVacia());
        accion(vista.boton("llamar"), ACENTO, BLANCO, this::llamar);
        accion(vista.boton("actualizar"), "#E4EDF4", AZUL, () -> {
            aviso(vista, "Espera actualizada. Datos de demostración.", false);
            actualizarTiempos();
        });
        dibujarCola(vista, 0, 0);
        tiempos.play();
    }

    private void dibujarCola(Vista vista, long animar, double origen) {
        VBox lista = (VBox) vista.region("lista");
        lista.getChildren().clear();
        Llegada[] llegadas = cola.aArreglo();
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
                tarjetas[pos++] = new Tarjeta(llegada, tiempo, nodo.etiqueta("alerta"));
                if ("enfermeria".equals(rol)) {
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
            if (nivel.getValue() == null || vista.texto("motivo").getText().isBlank()) {
                vista.etiqueta("error").setText("Selecciona un nivel superior e indica el motivo.");
                vista.texto("motivo").requestFocus();
                return;
            }
            VBox lista = (VBox) vista.region("lista");
            double origen = tarjeta.getLayoutY();
            cola.reclasificar(llegada.paciente().ci(), nivel(nivel.getValue()));
            dibujarCola(vista, llegada.numero(), origen);
            aviso(vista, "Llegada #" + llegada.numero() + " reclasificada.", false);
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
            Duration espera = Duration.between(tarjeta.llegada.fechaHora(), ahora);
            long segundos = Math.max(0, espera.toSeconds());
            tarjeta.tiempo.setText("%02d:%02d:%02d".formatted(segundos / 3600, segundos / 60 % 60, segundos % 60));
            boolean alerta = switch (tarjeta.llegada.nivel()) {
                case AMARILLO -> espera.compareTo(Duration.ofMinutes(30)) > 0;
                case VERDE -> espera.compareTo(Duration.ofHours(2)) > 0;
                case ROJO -> false;
            };
            mostrar(tarjeta.alerta, alerta);
        }
    }

    private void abrirRegistro() {
        Vista vista = new Vista("registro");
        poner("registrar", vista);
        fondo(vista.region("tarjeta"), BLANCO, 10);
        vista.eleccion("sexo").getItems().setAll("F", "M", "X");
        vista.eleccion("nivel").getItems().setAll("Rojo", "Amarillo", "Verde");
        vista.texto("ci").setPromptText("Prueba con 00000000015");
        accion(vista.boton("buscar"), "#E4EDF4", AZUL, () -> {
            String ci = vista.texto("ci").getText().trim();
            if (!ci.matches("[0-9]{11}")) {
                aviso(vista, "El carné debe contener 11 dígitos.", true);
                vista.texto("ci").requestFocus();
                return;
            }
            Paciente paciente = ci.equals(fichaDemo.ci()) ? fichaDemo : null;
            Llegada llegada = cola.buscarPorCI(ci);
            if (llegada != null) paciente = llegada.paciente();
            if (paciente == null) {
                aviso(vista, "Carné sin ficha de prueba. Completa los datos del paciente.", false);
                vista.texto("nombre").requestFocus();
                return;
            }
            vista.texto("nombre").setText(paciente.nombre());
            vista.fecha("nacimiento").setValue(paciente.fechaNacimiento());
            vista.eleccion("sexo").setValue(paciente.sexo());
            vista.texto("direccion").setText(paciente.direccion());
            vista.texto("telefono").setText(paciente.telefono());
            aviso(vista, "Ficha precargada.", false);
        });
        accion(vista.boton("guardar"), ACENTO, BLANCO, () -> {
            try {
                LocalDateTime ahora = LocalDateTime.now(reloj);
                if (vista.texto("motivo").getText().isBlank()) {
                    throw new IllegalArgumentException("Indica el motivo de la consulta.");
                }
                Paciente paciente = new Paciente(vista.texto("ci").getText().trim(), vista.texto("nombre").getText().trim(),
                        vista.fecha("nacimiento").getValue(), vista.eleccion("sexo").getValue(),
                        vista.texto("direccion").getText().trim(), vista.texto("telefono").getText().trim());
                boolean embarazo = ((CheckBox) vista.objeto("embarazada")).isSelected();
                cola.insertar(new Llegada(secuencia, paciente, ahora, nivel(vista.eleccion("nivel").getValue()),
                        embarazo, EstadoLlegada.EN_ESPERA));
                aviso(vista, "Llegada #" + secuencia++ + " registrada en la muestra.", false);
            } catch (IllegalArgumentException ex) {
                aviso(vista, ex.getMessage(), true);
            }
        });
    }

    private void llamar() {
        if (atencion == null) atencion = cola.extraer();
        abrirAtencion();
    }

    private void abrirAtencion() {
        Vista vista = new Vista("atencion");
        poner("atender", vista);
        fondo(vista.region("tarjeta"), BLANCO, 10);
        vista.etiqueta("paciente").setText(atencion == null ? "Sin atención abierta"
                : "#" + atencion.numero() + " · " + atencion.paciente().nombre());
        mostrar(vista.region("formulario"), atencion != null);
        vista.boton("llamar").setDisable(atencion != null || cola.estaVacia());
        accion(vista.boton("llamar"), ACENTO, BLANCO, this::llamar);
        vista.eleccion("destino").getItems().setAll("Alta", "Remisión al hospital", "Ingreso en observación");
        mostrar(vista.region("remision"), false);
        vista.eleccion("destino").valueProperty().addListener((obs, anterior, valor) ->
                mostrar(vista.region("remision"), "Remisión al hospital".equals(valor)));
        @SuppressWarnings("unchecked")
        ComboBox<String> diagnostico = (ComboBox<String>) vista.objeto("diagnostico");
        diagnostico.getItems().setAll("Fiebre", "Dolor abdominal", "Cefalea");
        accion(vista.boton("finalizar"), ACENTO, BLANCO, () -> {
            String destino = vista.eleccion("destino").getValue();
            if (diagnostico.getEditor().getText().isBlank() || vista.texto("tratamiento").getText().isBlank() || destino == null) {
                aviso(vista, "Completa diagnóstico, tratamiento y destino.", true);
                return;
            }
            if ("Remisión al hospital".equals(destino) && vista.texto("presuntivo").getText().isBlank()) {
                aviso(vista, "Indica el diagnóstico presuntivo para la remisión.", true);
                vista.texto("presuntivo").requestFocus();
                return;
            }
            long numero = atencion.numero();
            atencion = null;
            vista.etiqueta("paciente").setText("Sin atención abierta");
            aviso(vista, "Atención #" + numero + " finalizada en la muestra.", false);
            mostrar(vista.region("formulario"), false);
            vista.boton("llamar").setDisable(cola.estaVacia());
        });
    }

    private void abrirReportes() {
        Vista vista = new Vista("reportes");
        poner("reportes", vista);
        LocalDateTime ahora = LocalDateTime.now(reloj);
        LocalDate hoy = ahora.minusHours(7).toLocalDate();
        vista.fecha("fecha").setValue(hoy);
        vista.eleccion("tipo").getItems().setAll(REPORTES);
        vista.eleccion("tipo").getSelectionModel().selectFirst();
        accion(vista.boton("consultar"), ACENTO, BLANCO, () -> cargarReporte(vista, hoy));
        cargarReporte(vista, hoy);
    }

    private void cargarReporte(Vista vista, LocalDate hoy) {
        LocalDate fecha = vista.fecha("fecha").getValue();
        if (fecha == null) {
            vista.etiqueta("periodo").setText("Selecciona una fecha de guardia.");
            vista.fecha("fecha").requestFocus();
            return;
        }
        vista.etiqueta("periodo").setText(fecha.format(FECHA) + " 07:00 → " + fecha.plusDays(1).format(FECHA)
                + " 07:00  ·  Datos ficticios");
        @SuppressWarnings("unchecked")
        TableView<String[]> tabla = (TableView<String[]>) vista.objeto("tabla");
        tabla.getColumns().clear();
        tabla.getItems().clear();
        int tipo = vista.eleccion("tipo").getSelectionModel().getSelectedIndex();
        Reporte reporte = switch (tipo) {
            case 1 -> new Reporte(new String[]{"Diagnóstico", "Atenciones"}, new String[][]{{"Cefalea", "8"}, {"Fiebre", "6"}, {"Dolor abdominal", "3"}});
            case 2 -> new Reporte(new String[]{"Destino", "Atenciones"}, new String[][]{{"Alta", "13"}, {"Remisión al hospital", "2"}, {"Ingreso en observación", "2"}});
            case 3 -> new Reporte(new String[]{"Estado de llegada", "Llegadas"}, new String[][]{{"En espera", "6"}, {"En atención", "1"}, {"Atendido", "17"}});
            case 4 -> new Reporte(new String[]{"Nivel", "Promedio (min)", "Máximo (min)"}, new String[][]{{"Rojo", "4", "7"}, {"Amarillo", "18", "39"}, {"Verde", "49", "105"}});
            case 5 -> new Reporte(new String[]{"Nivel", "Destino", "Atenciones"}, new String[][]{{"Rojo", "Remisión al hospital", "2"}, {"Amarillo", "Alta", "6"}, {"Verde", "Alta", "7"}});
            case 6 -> new Reporte(new String[]{"Nivel", "Diagnóstico", "Atenciones"}, new String[][]{{"Amarillo", "Fiebre", "6"}, {"Verde", "Cefalea", "8"}});
            default -> new Reporte(new String[]{"Nivel de triaje", "Llegadas"}, new String[][]{{"Rojo", "3"}, {"Amarillo", "9"}, {"Verde", "12"}});
        };
        for (int i = 0; i < reporte.titulos.length; i++) {
            int columna = i;
            TableColumn<String[], String> encabezado = new TableColumn<>(reporte.titulos[i]);
            encabezado.setCellValueFactory(celda -> new ReadOnlyStringWrapper(celda.getValue()[columna]));
            tabla.getColumns().add(encabezado);
        }
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.setPlaceholder(new Label("Sin datos para esta guardia"));
        if (hoy.equals(fecha)) tabla.getItems().setAll(reporte.filas);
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

    private record Tarjeta(Llegada llegada, Label tiempo, Label alerta) { }
    private record Reporte(String[] titulos, String[][] filas) { }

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
        ChoiceBox<String> eleccion(String id) { return (ChoiceBox<String>) objeto(id); }
    }
}
