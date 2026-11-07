package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.CanalNotificacion;
import co.edu.udistrital.accionesud.identidad.dominio.PreferenciaNotificacion;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PreferenciaNotificacionRepositorio
        extends JpaRepository<PreferenciaNotificacion, PreferenciaNotificacion.Clave> {

    @Query("SELECT p FROM PreferenciaNotificacion p WHERE p.id.usuarioId = :usuarioId")
    List<PreferenciaNotificacion> deUsuario(UUID usuarioId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PreferenciaNotificacion p WHERE p.id.usuarioId = :usuarioId")
    int borrarDeUsuario(UUID usuarioId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PreferenciaNotificacion p WHERE p.id.usuarioId = :usuarioId AND p.id.canal = :canal")
    int borrarCanalDeUsuario(UUID usuarioId, CanalNotificacion canal);
}
