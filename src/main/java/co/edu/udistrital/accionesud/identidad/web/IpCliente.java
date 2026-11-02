package co.edu.udistrital.accionesud.identidad.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * IP del cliente: la de {@code X-Real-IP}, que fija inf01. ms01 solo es alcanzable
 * por la red backend, así que la cabecera es confiable; sin ella, la del socket.
 */
final class IpCliente {

    static final String CABECERA = "X-Real-IP";

    private IpCliente() {
    }

    static String de(String ipReal, HttpServletRequest peticion) {
        return ipReal == null || ipReal.isBlank() ? peticion.getRemoteAddr() : ipReal.trim();
    }
}
