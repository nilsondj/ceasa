package br.com.fastshop.gan.parametros.repository;

import br.com.fastshop.gan.parametros.domain.ContadorSequencia;
import br.com.fastshop.gan.parametros.domain.TipoDocumentoId;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContadorSequenciaRepository extends JpaRepository<ContadorSequencia, Long> {

    Optional<ContadorSequencia> findByTipoAndFilial(TipoDocumentoId tipo, String filial);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ContadorSequencia c WHERE c.tipo = :tipo AND c.filial = :filial")
    Optional<ContadorSequencia> buscarComLock(@Param("tipo") TipoDocumentoId tipo, @Param("filial") String filial);
}
