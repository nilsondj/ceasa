package br.com.fastshop.gan.parametros.repository;

import br.com.fastshop.gan.parametros.domain.ParametroFilial;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ParametroFilialRepository extends JpaRepository<ParametroFilial, Long> {

    Optional<ParametroFilial> findByEmpresaAndFilial(Integer empresa, String filial);

    /** Lock pessimista de linha — equivalente ao {@code RLock()} do caminho legado, mas com
     *  timeout do próprio banco/driver em vez de espera indefinida (correção deliberada; ver
     *  achado da Fase 2 sobre ausência de timeout no {@code do while .t.} original). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ParametroFilial p WHERE p.empresa = :empresa AND p.filial = :filial")
    Optional<ParametroFilial> buscarComLock(@Param("empresa") Integer empresa, @Param("filial") String filial);
}
