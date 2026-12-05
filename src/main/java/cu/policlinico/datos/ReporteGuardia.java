package cu.policlinico.datos;

public enum ReporteGuardia {
    NIVEL("Llegadas por nivel", new String[]{"Nivel de triaje", "Llegadas"}, """
        SELECT initcap(n.codigo), count(l.id_llegada)
        FROM nivel_triaje n LEFT JOIN llegada l ON l.nivel_triaje=n.codigo AND l.inicio_guardia=?
        GROUP BY n.codigo,n.orden ORDER BY n.orden
        """),
    DIAGNOSTICO("Atenciones por diagnóstico", new String[]{"Diagnóstico", "Atenciones"}, """
        SELECT d.nombre, count(*)
        FROM llegada l JOIN atencion a ON a.id_llegada=l.id_llegada
        JOIN diagnostico d ON d.id_diagnostico=a.id_diagnostico
        WHERE l.inicio_guardia=? AND a.hora_fin IS NOT NULL
        GROUP BY d.nombre ORDER BY d.nombre
        """),
    DESTINO("Atenciones por destino", new String[]{"Destino", "Atenciones"}, """
        SELECT d.descripcion, count(*)
        FROM llegada l JOIN atencion a ON a.id_llegada=l.id_llegada
        JOIN destino_paciente d ON d.codigo=a.destino
        WHERE l.inicio_guardia=? AND a.hora_fin IS NOT NULL
        GROUP BY d.codigo,d.descripcion ORDER BY d.codigo
        """),
    ESTADO("Llegadas por estado", new String[]{"Estado de llegada", "Llegadas"}, """
        SELECT e.descripcion, count(l.id_llegada)
        FROM estado_llegada e LEFT JOIN llegada l ON l.estado=e.codigo AND l.inicio_guardia=?
        GROUP BY e.codigo,e.descripcion ORDER BY e.codigo
        """),
    ESPERA("Tiempos de espera", new String[]{"Nivel", "Promedio (min)", "Máximo (min)"}, """
        SELECT initcap(n.codigo),
               round(avg(extract(epoch FROM (a.hora_inicio-l.fecha_hora_llegada))/60),2),
               round(max(extract(epoch FROM (a.hora_inicio-l.fecha_hora_llegada))/60),2)
        FROM llegada l JOIN atencion a ON a.id_llegada=l.id_llegada
        JOIN nivel_triaje n ON n.codigo=l.nivel_triaje
        WHERE l.inicio_guardia=? GROUP BY n.codigo,n.orden ORDER BY n.orden
        """),
    DESTINOS_POR_NIVEL("Destinos por nivel", new String[]{"Nivel", "Destino", "Atenciones"}, """
        SELECT initcap(n.codigo), d.descripcion, count(*)
        FROM llegada l JOIN atencion a ON a.id_llegada=l.id_llegada
        JOIN nivel_triaje n ON n.codigo=l.nivel_triaje
        JOIN destino_paciente d ON d.codigo=a.destino
        WHERE l.inicio_guardia=? AND a.hora_fin IS NOT NULL
        GROUP BY n.codigo,n.orden,d.codigo,d.descripcion ORDER BY n.orden,d.codigo
        """),
    DIAGNOSTICOS_POR_NIVEL("Diagnósticos por nivel", new String[]{"Nivel", "Diagnóstico", "Atenciones"}, """
        SELECT initcap(n.codigo), d.nombre, count(*)
        FROM llegada l JOIN atencion a ON a.id_llegada=l.id_llegada
        JOIN nivel_triaje n ON n.codigo=l.nivel_triaje
        JOIN diagnostico d ON d.id_diagnostico=a.id_diagnostico
        WHERE l.inicio_guardia=? AND a.hora_fin IS NOT NULL
        GROUP BY n.codigo,n.orden,d.nombre ORDER BY n.orden,d.nombre
        """);

    private final String titulo;
    private final String[] columnas;
    private final String sql;

    ReporteGuardia(String titulo, String[] columnas, String sql) {
        this.titulo = titulo;
        this.columnas = columnas;
        this.sql = sql;
    }

    public String[] columnas() { return columnas.clone(); }
    String sql() { return sql; }
    @Override public String toString() { return titulo; }
}
