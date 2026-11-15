package co.edu.udistrital.accionesud.identidad.servicio;

import co.edu.udistrital.accionesud.identidad.dominio.CertificacionComisionista;
import co.edu.udistrital.accionesud.identidad.dominio.EstadoUsuario;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import co.edu.udistrital.accionesud.identidad.repositorio.CertificacionRepositorio;
import co.edu.udistrital.accionesud.identidad.repositorio.UsuarioRepositorio;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Comisionistas para ms12 (escenario 6): identidad y certificación vigente. Solo aparecen
 * los que tienen el rol COMISIONISTA, la cuenta habilitada (ACTIVO u
 * OPERACIONES_RESTRINGIDAS) y la certificación sin vencer. Sin correo ni teléfono: el
 * catálogo lo ve cualquier inversionista.
 */
@Service
public class ComisionistasServicio {

    private static final Set<EstadoUsuario> HABILITADOS =
        EnumSet.of(EstadoUsuario.ACTIVO, EstadoUsuario.OPERACIONES_RESTRINGIDAS);

    private final UsuarioRepositorio usuarios;
    private final CertificacionRepositorio certificaciones;
    private final Clock reloj;

    public ComisionistasServicio(UsuarioRepositorio usuarios, CertificacionRepositorio certificaciones, Clock reloj) {
        this.usuarios = usuarios;
        this.certificaciones = certificaciones;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public List<Comisionista> listar() {
        List<Usuario> lista = usuarios.conRol(Rol.COMISIONISTA, HABILITADOS);
        Map<UUID, CertificacionComisionista> porUsuario = certificaciones
            .findAllById(lista.stream().map(Usuario::getId).toList()).stream()
            .collect(Collectors.toMap(CertificacionComisionista::getUsuarioId, Function.identity()));
        LocalDate hoy = LocalDate.now(reloj);
        return lista.stream()
            .map(u -> de(u, porUsuario.get(u.getId())))
            .filter(c -> c.certificacion() != null && !c.certificacion().vigenteHasta().isBefore(hoy))
            .toList();
    }

    @Transactional(readOnly = true)
    public Optional<Comisionista> obtener(UUID id) {
        return listar().stream().filter(c -> c.id().equals(id)).findFirst();
    }

    private static Comisionista de(Usuario u, CertificacionComisionista certificacion) {
        return new Comisionista(u.getId(), u.getNombre(), u.getApellido(), u.getEstado(),
            certificacion == null ? null : certificacion.datos(), u.getCreadoEn().toString());
    }

    /** Comisionista habilitado y certificado. */
    public record Comisionista(UUID id, String nombre, String apellido, EstadoUsuario estado,
            CertificacionComisionista.Datos certificacion, String desde) {
    }
}
