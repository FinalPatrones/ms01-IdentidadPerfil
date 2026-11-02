package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.dominio.Usuario;
import java.util.List;
import org.springframework.data.domain.Page;

/** Respuesta paginada de {@code GET /admin/usuarios}. */
public record PaginaUsuarios(List<RespuestaUsuarioAdmin> contenido, int pagina, int tamano, long total) {

    public static PaginaUsuarios de(Page<Usuario> pagina) {
        return new PaginaUsuarios(pagina.getContent().stream().map(RespuestaUsuarioAdmin::de).toList(),
            pagina.getNumber(), pagina.getSize(), pagina.getTotalElements());
    }
}
