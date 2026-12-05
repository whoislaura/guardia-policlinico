package cu.policlinico.datos;

import cu.policlinico.modelo.NivelTriaje;

import org.junit.jupiter.api.Test;
import javax.sql.DataSource;
import java.lang.reflect.Proxy;
import java.sql.*;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;

class LlegadaJdbcDAOTest {
    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},handler);
    }
    @Test void rechazoDeEntradaNoAbreConexion() {
        DataSource ds=proxy(DataSource.class,(obj,m,args)->{throw new AssertionError("No debe conectar");});
        assertThrows(IllegalArgumentException.class,()->new LlegadaJdbcDAO(ds).reclasificarPersistida(
                1,NivelTriaje.ROJO,NivelTriaje.VERDE,"Motivo",LocalDateTime.now()));
    }
    @Test void errorDeLecturaRevierteYCierraTransaccion() {
        boolean[] rollbackYCierre=new boolean[2];
        PreparedStatement st=proxy(PreparedStatement.class,(obj,m,args)->{
            if(m.getName().equals("execute")) return true;
            if(m.getName().equals("executeQuery")) throw new SQLException("Fallo simulado");
            return null;
        });
        Connection c=proxy(Connection.class,(obj,m,args)->{
            if(m.getName().equals("prepareStatement")) return st;
            if(m.getName().equals("rollback")) rollbackYCierre[0]=true;
            if(m.getName().equals("close")) rollbackYCierre[1]=true;
            if(m.getName().equals("commit")) fail("No debe confirmar");
            return null;
        });
        DataSource ds=proxy(DataSource.class,(obj,m,args)->c);
        assertThrows(SQLException.class,()->new LlegadaJdbcDAO(ds).reclasificarPersistida(
                1,NivelTriaje.VERDE,NivelTriaje.ROJO,"Empeora",LocalDateTime.now()));
        assertTrue(rollbackYCierre[0]);assertTrue(rollbackYCierre[1]);
    }
}
