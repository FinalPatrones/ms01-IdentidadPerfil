package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.dominio.EventoOutbox;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.OutboxRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Registro de inversionistas (S3-05 · RF-01 · CU-08). */
@Service
public class RegistroServicio {

    public static final String EVENTO_USUARIO_REGISTRADO = "UsuarioRegistrado";

    private final UsuarioRepositorio usuarios;
    private final OutboxRepositorio outbox;
    private final PasswordEncoder codificador;
    private final JsonMapper json;
    private final Clock reloj;

    public RegistroServicio(
            UsuarioRepositorio usuarios, OutboxRepositorio outbox, PasswordEncoder codificador,
            JsonMapper json, Clock reloj) {
        this.usuarios = usuarios;
        this.outbox = outbox;
        this.codificador = codificador;
        this.json = json;
        this.reloj = reloj;
    }

    /**
     * Crea el usuario y deja {@code UsuarioRegistrado} en el outbox en la misma
     * transacción; ms05 lo consume para abrir la cuenta en Alpaca.
     */
    @Transactional
    public Usuario registrar(SolicitudRegistro solicitud) {
        if (usuarios.existsByCorreo(Usuario.normalizarCorreo(solicitud.correo()))) {
            throw new CorreoYaRegistradoException();
        }
        Instant ahora = reloj.instant();
        Usuario usuario = Usuario.nuevoInversionista(
            solicitud.correo(), solicitud.nombre(), solicitud.apellido(), solicitud.telefono(),
            codificador.encode(solicitud.contrasena()), ahora);
        try {
            usuarios.saveAndFlush(usuario);
        } catch (DataIntegrityViolationException e) {
            // Dos registros simultáneos con el mismo correo: gana el índice único.
            throw new CorreoYaRegistradoException(e);
        }
        outbox.save(eventoRegistrado(usuario, ahora));
        return usuario;
    }

    private EventoOutbox eventoRegistrado(Usuario usuario, Instant ahora) {
        UUID idEvento = UUID.randomUUID();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", idEvento.toString());
        payload.put("tipo", EVENTO_USUARIO_REGISTRADO);
        payload.put("ocurridoEn", ahora.toString());
        payload.put("usuarioId", usuario.getId().toString());
        payload.put("correo", usuario.getCorreo());
        payload.put("nombre", usuario.getNombre());
        payload.put("apellido", usuario.getApellido());
        payload.put("telefono", usuario.getTelefono());
        payload.put("roles", usuario.getRoles().stream().map(Rol::name).sorted().toList());
        return new EventoOutbox(
            idEvento, "Usuario", usuario.getId(), EVENTO_USUARIO_REGISTRADO, json.writeValueAsString(payload), ahora);
    }

    /** Datos de entrada ya validados por la capa web. */
    public record SolicitudRegistro(
            String nombre, String apellido, String correo, String telefono, String contrasena) {

        @Override
        public String toString() {
            // Nunca imprimir la contraseña.
            return "SolicitudRegistro[correo=" + correo + "]";
        }
    }
}
