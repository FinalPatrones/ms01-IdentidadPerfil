package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.RefreshToken;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RefreshTokenRepositorio extends JpaRepository<RefreshToken, UUID> {

    /** Bloquea la fila: dos refrescos simultáneos con el mismo token no rotan dos veces. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RefreshToken r WHERE r.hashToken = :hash")
    Optional<RefreshToken> buscarParaRotar(String hash);

    @Query("SELECT r FROM RefreshToken r WHERE r.hashToken = :hash")
    Optional<RefreshToken> buscarPorHash(String hash);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE RefreshToken r SET r.revocadoEn = :ahora WHERE r.usuarioId = :usuarioId AND r.revocadoEn IS NULL")
    int revocarTodos(UUID usuarioId, Instant ahora);
}
