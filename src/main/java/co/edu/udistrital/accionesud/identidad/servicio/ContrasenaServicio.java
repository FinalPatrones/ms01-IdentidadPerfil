package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.PropiedadesMs01;
import co.edu.udistrital.accionesud.identidad.PropiedadesRegistro;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.mfa.AlmacenMfa;
import co.edu.udistrital.accionesud.identidad.mfa.AlmacenesConfig;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaInvalidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigoMfaVencidoException;
import co.edu.udistrital.accionesud.identidad.mfa.CodigosMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfa;
import co.edu.udistrital.accionesud.identidad.mfa.EnvioMfaException;
import co.edu.udistrital.accionesud.identidad.mfa.IntentosMfaAgotadosException;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import co.edu.udistrital.accionesud.identidad.sesion.LimitesAcceso;
import co.edu.udistrital.accionesud.identidad.sesion.SesionServicio;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recuperación y cambio de contraseña (HU-11 · RF-38 · CU-24). La recuperación usa
 * un código de un solo uso enviado por ms08 al canal del MFA (correo por defecto),
 * guardado aparte del MFA ({@code recuperacion:{userId}} en db05). Al cambiar la
 * contraseña se cierran todas las sesiones (HU-11 CA2). Los usuarios internos que
 * crea un administrador definen su primera contraseña por este mismo camino.
 */
@Service
public class ContrasenaServicio {

    private static final String VENCIDO = "El código venció o no existe; solicite uno nuevo";

    private final UsuarioRepositorio usuarios;
    private final PasswordEncoder codificador;
    private final CodigosMfa codigos;
    private final AlmacenMfa almacen;
    private final EnvioMfa envio;
    private final SesionServicio sesiones;
    private final LimitesAcceso limites;
    private final Clock reloj;
    private final Duration vigencia;
    private final int intentosMaximos;
    private final boolean porCorreo;
    private final int enviosMaximos;
    private final Duration ventanaEnvios;

    public ContrasenaServicio(
            UsuarioRepositorio usuarios, PasswordEncoder codificador, CodigosMfa codigos,
            @Qualifier(AlmacenesConfig.RECUPERACION) AlmacenMfa almacen, EnvioMfa envio, SesionServicio sesiones,
            LimitesAcceso limites, Clock reloj, PropiedadesMs01 ms01, PropiedadesRegistro registro) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.codigos = codigos;
        this.almacen = almacen;
        this.envio = envio;
        this.sesiones = sesiones;
        this.limites = limites;
        this.reloj = reloj;
        this.vigencia = ms01.mfa().vigencia();
        this.intentosMaximos = ms01.mfa().intentosMaximos();
        this.porCorreo = ms01.mfa().porCorreo();
        this.enviosMaximos = registro.enviosMaximos();
        this.ventanaEnvios = registro.ventanaEnvios();
    }

    /**
     * Envía el código de recuperación. Responde igual exista o no el correo (HU-11
     * CA1); la espera entre envíos se cuenta por correo, también si no existe.
     */
    public void solicitar(String correo) {
        limites.esperarEntreEnvios(AlmacenesConfig.RECUPERACION, LimitesAcceso.huellaCorreo(correo));
        Optional<Usuario> encontrado = usuarios.findByCorreo(Usuario.normalizarCorreo(correo))
            .filter(u -> u.getEstado().permiteSesion());
        if (encontrado.isEmpty()) {
            return;
        }
        Usuario usuario = encontrado.get();
        if (almacen.registrarEnvio(usuario.getId(), ventanaEnvios) > enviosMaximos) {
            throw new EnviosAgotadosException();
        }
        String codigo = codigos.generar();
        almacen.guardar(usuario.getId(), codigos.hash(usuario.getId(), codigo), vigencia);
        try {
            envio.enviarCodigo(AutenticacionServicio.destino(usuario, porCorreo), codigo);
        } catch (EnvioMfaException e) {
            almacen.eliminar(usuario.getId());
            throw e;
        }
    }

    /** Valida el código, cambia la contraseña, cierra las sesiones y levanta el bloqueo del login. */
    @Transactional
    public void restablecer(String correo, String codigo, String nueva) {
        Usuario usuario = usuarios.findByCorreo(Usuario.normalizarCorreo(correo))
            .filter(u -> u.getEstado().permiteSesion())
            .orElseThrow(() -> new CodigoMfaVencidoException(VENCIDO));
        String hashGuardado = almacen.obtener(usuario.getId())
            .orElseThrow(() -> new CodigoMfaVencidoException(VENCIDO));
        if (!codigos.coincide(usuario.getId(), codigo, hashGuardado)) {
            long intentos = almacen.registrarIntentoFallido(usuario.getId());
            int restantes = (int) Math.max(0, intentosMaximos - intentos);
            if (restantes == 0) {
                almacen.eliminar(usuario.getId());
                throw new IntentosMfaAgotadosException("Se agotaron los intentos; solicite un código nuevo");
            }
            throw new CodigoMfaInvalidoException(restantes);
        }
        almacen.eliminar(usuario.getId());
        guardarNueva(usuario, nueva);
        limites.desbloquear(correo);
    }

    /** Cambio con la sesión abierta: exige la contraseña actual y cierra todas las sesiones. */
    @Transactional
    public void cambiar(UUID usuarioId, String actual, String nueva) {
        Usuario usuario = usuarios.findById(usuarioId).orElseThrow(UsuarioNoEncontradoException::new);
        if (!codificador.matches(actual, usuario.getHashContrasena())) {
            throw new DatosRegistroInvalidosException(
                Map.of("contrasenaActual", "no coincide con la contraseña actual"));
        }
        if (actual.equals(nueva)) {
            throw new DatosRegistroInvalidosException(Map.of("contrasenaNueva", "debe ser distinta de la actual"));
        }
        guardarNueva(usuario, nueva);
    }

    private void guardarNueva(Usuario usuario, String nueva) {
        usuario.cambiarContrasena(codificador.encode(nueva), reloj.instant());
        usuarios.save(usuario);
        sesiones.revocarTodas(usuario);
    }
}
