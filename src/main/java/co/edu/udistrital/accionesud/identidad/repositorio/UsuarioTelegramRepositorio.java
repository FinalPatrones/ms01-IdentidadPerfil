package co.edu.udistrital.accionesud.identidad.repositorio;

import co.edu.udistrital.accionesud.identidad.dominio.UsuarioTelegram;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioTelegramRepositorio extends JpaRepository<UsuarioTelegram, UUID> {

    Optional<UsuarioTelegram> findByChatId(String chatId);
}
