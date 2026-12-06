package cu.policlinico.servicio;

import cu.policlinico.datos.UsuarioCuenta;
import cu.policlinico.datos.UsuarioDAO;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class ServicioAutenticacion {
    private static final int ITERACIONES = 210_000;
    private final UsuarioDAO usuarios;

    public ServicioAutenticacion(UsuarioDAO usuarios) {
        if (usuarios == null) throw new IllegalArgumentException("Configure el acceso a usuarios.");
        this.usuarios = usuarios;
    }

    public Sesion autenticar(String nombre, char[] contrasena) {
        try {
            if (nombre == null || nombre.isBlank() || contrasena == null || contrasena.length == 0) {
                throw new IllegalArgumentException("Introduzca usuario y contraseña.");
            }
            if (nombre.trim().length() > 60) {
                throw new IllegalArgumentException("El usuario admite hasta 60 caracteres.");
            }
            UsuarioCuenta cuenta = usuarios.buscarActivo(nombre.trim());
            if (cuenta == null || !verificar(contrasena, cuenta.hashContrasena())) {
                throw new SecurityException("Usuario o contraseña incorrectos.");
            }
            return new Sesion(cuenta.nombre(), cuenta.rol(), cuenta.codigoMedico());
        } catch (SQLException ex) {
            throw new IllegalStateException("No se pudo iniciar sesión. Compruebe la conexión.", ex);
        } finally {
            if (contrasena != null) Arrays.fill(contrasena, '\0');
        }
    }

    public static String generarHash(char[] contrasena) {
        if (contrasena == null || contrasena.length == 0) {
            throw new IllegalArgumentException("La contraseña no puede estar vacía.");
        }
        try {
            byte[] sal = new byte[16];
            new SecureRandom().nextBytes(sal);
            byte[] hash = derivar(contrasena, sal, ITERACIONES);
            return "pbkdf2$" + ITERACIONES + "$" + Base64.getEncoder().encodeToString(sal)
                    + "$" + Base64.getEncoder().encodeToString(hash);
        } finally {
            Arrays.fill(contrasena, '\0');
        }
    }

    private static boolean verificar(char[] contrasena, String almacenado) {
        if (almacenado == null) return false;
        try {
            String[] partes = almacenado.split("\\$", -1);
            if (partes.length != 4 || !partes[0].equals("pbkdf2")) return false;
            int iteraciones = Integer.parseInt(partes[1]);
            if (iteraciones < 100_000 || iteraciones > 2_000_000) return false;
            byte[] sal = Base64.getDecoder().decode(partes[2]);
            byte[] esperado = Base64.getDecoder().decode(partes[3]);
            if (sal.length < 16 || sal.length > 64 || esperado.length != 32) return false;
            return MessageDigest.isEqual(esperado, derivar(contrasena, sal, iteraciones));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static byte[] derivar(char[] contrasena, byte[] sal, int iteraciones) {
        PBEKeySpec clave = new PBEKeySpec(contrasena, sal, iteraciones, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(clave).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("No se pudo comprobar la contraseña.", ex);
        } finally {
            clave.clearPassword();
        }
    }
}
