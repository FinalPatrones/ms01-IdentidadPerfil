package co.edu.udistrital.accionesud.identidad.web.dto;

import co.edu.udistrital.accionesud.identidad.servicio.AvatarServicio.VistaAvatar;

/**
 * Avatar del usuario (AUD-232): {@code PREDETERMINADO} o {@code FOTO}, el color propio
 * ({@code #RRGGBB}, paleta v1) y la URL de la imagen, con la versión en {@code ?v=}.
 */
public record RespuestaAvatar(String tipo, String color, String url) {

    public static RespuestaAvatar de(VistaAvatar vista) {
        return vista == null ? null : new RespuestaAvatar(vista.tipo().name(), vista.color(), vista.url());
    }
}
