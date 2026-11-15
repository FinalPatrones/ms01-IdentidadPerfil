package co.edu.udistrital.accionesud.identidad.web;

import co.edu.udistrital.accionesud.identidad.config.OpenApiConfig;
import co.edu.udistrital.accionesud.identidad.dominio.Rol;
import co.edu.udistrital.accionesud.identidad.jwt.EmisorTokens;
import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio;
import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio.Imagen;
import co.edu.udistrital.accionesud.identidad.web.dto.RespuestaAvatar;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Foto de perfil y avatar de color (AUD-232 · HU-13 CA4–CA6). La foto llega ya recortada por
 * el navegador (PNG 256 × 256 en círculo); ms01 la valida, la vuelve a codificar y la guarda
 * en db21. La imagen se sirve por aquí: el contenedor de db21 es privado.
 */
@RestController
@RequestMapping("/usuarios")
@SecurityRequirement(name = OpenApiConfig.JWT)
public class AvatarControlador {

    private static final CacheControl UN_ANO = CacheControl.maxAge(java.time.Duration.ofDays(365))
        .cachePrivate().immutable();

    private final AvatarServicio avatares;

    public AvatarControlador(AvatarServicio avatares) {
        this.avatares = avatares;
    }

    @Operation(tags = OpenApiConfig.TAG_PERFIL, summary = "Subir o reemplazar mi foto de perfil",
        description = "multipart/form-data con `archivo`: PNG de exactamente 256 × 256 px, hasta 256 KB, recortado "
            + "en círculo con las esquinas transparentes (el frontend lo prepara a partir de PNG, JPG o WebP). "
            + "Máximo 10 cambios por hora.")
    @ApiResponse(responseCode = "200", description = "Foto guardada; `url` trae la versión nueva")
    @ApiResponse(responseCode = "413", description = "Supera 256 KB")
    @ApiResponse(responseCode = "415", description = "No es PNG")
    @ApiResponse(responseCode = "422", description = "No mide 256 × 256, no está recortada en círculo o está dañada")
    @ApiResponse(responseCode = "429", description = "Demasiados cambios de foto en la última hora")
    @ApiResponse(responseCode = "503", description = "db21 no disponible o no configurado")
    @PutMapping(path = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RespuestaAvatar subir(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @RequestPart("archivo") MultipartFile archivo) throws IOException {
        return RespuestaAvatar.de(avatares.subirFoto(UsuarioControlador.usuario(token), archivo.getBytes()));
    }

    @Operation(tags = OpenApiConfig.TAG_PERFIL, summary = "Quitar mi foto de perfil",
        description = "Vuelve al ícono de color propio del usuario.")
    @ApiResponse(responseCode = "200", description = "Avatar predeterminado")
    @DeleteMapping("/me/avatar")
    public RespuestaAvatar quitar(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token) {
        return RespuestaAvatar.de(avatares.quitarFoto(UsuarioControlador.usuario(token)));
    }

    @Operation(tags = OpenApiConfig.TAG_PERFIL, summary = "Imagen de perfil de un usuario",
        description = "La foto (image/png) o el ícono de color (image/svg+xml). La ve el propio usuario, el "
            + "administrador, cualquiera si el dueño es comisionista y el comisionista si el dueño es su cliente "
            + "(asociación vigente en ms12). Se cachea un año: la URL cambia (`?v=`) cuando cambia la imagen.")
    @ApiResponse(responseCode = "200", description = "Imagen")
    @ApiResponse(responseCode = "304", description = "Sin cambios (If-None-Match)")
    @ApiResponse(responseCode = "404", description = "No existe o no hay permiso para verla")
    @ApiResponse(responseCode = "503", description = "db21 no disponible")
    @GetMapping("/{id}/avatar")
    public ResponseEntity<byte[]> imagen(@Parameter(hidden = true) @AuthenticationPrincipal Jwt token,
            @PathVariable UUID id,
            @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false) String siCambio) {
        Imagen imagen = avatares.imagen(UsuarioControlador.usuario(token), roles(token), id);
        String etag = "\"" + imagen.etag() + "\"";
        if (etag.equals(siCambio)) {
            return ResponseEntity.status(304).eTag(etag).cacheControl(UN_ANO).build();
        }
        ResponseEntity.BodyBuilder respuesta = ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(imagen.tipoContenido()))
            .cacheControl(UN_ANO)
            .eTag(etag)
            .header("X-Content-Type-Options", "nosniff");
        if (AvatarServicio.SVG.equals(imagen.tipoContenido())) {
            respuesta.header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'");
        }
        return respuesta.body(imagen.contenido());
    }

    static Set<Rol> roles(Jwt token) {
        List<String> nombres = token.getClaimAsStringList(EmisorTokens.CLAIM_ROLES);
        Set<Rol> roles = EnumSet.noneOf(Rol.class);
        if (nombres != null) {
            for (String nombre : nombres) {
                for (Rol rol : Rol.values()) {
                    if (rol.name().equals(nombre)) {
                        roles.add(rol);
                    }
                }
            }
        }
        return roles;
    }
}
